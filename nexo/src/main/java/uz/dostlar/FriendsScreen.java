package uz.dostlar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

public class FriendsScreen extends BaseScreen {
    private int tab, page, ticks;
    private EditBox box;
    private JsonArray results = new JsonArray();
    private String query = "";
    private boolean search;
    private String shown = "";

    public FriendsScreen(Screen parent) {
        super("Nexo", parent);
    }

    private interface Row { void draw(int x, int y); }

    private static String snapshot() {
        JsonObject copy = Social.state.deepCopy();
        copy.remove("events");
        return copy + "" + Social.invites.keySet();
    }

    @Override
    public void tick() {
        if (tab == 2 && box != null && !box.getValue().equals(query)) {
            query = box.getValue();
            page = 0;
            search = true;
            refreshView();
        } else if (++ticks % 10 == 0 && tab != 1 && !snapshot().equals(shown)) {
            search = tab == 2 && getFocused() == box;
            refreshView();
        }
    }

    private void open(int t) {
        tab = t;
        page = 0;
        status = "";
        box = null;
        refreshView();
    }

    private void act(String path, String target) {
        JsonObject body = new JsonObject();
        body.addProperty("target", target);
        Api.send(path, body, r -> {
            status = r.has("error") ? L.t("Failed", "Bajarilmadi") : "";
            Social.poll();
        });
    }

    private JsonArray list(String key) {
        return Social.state.has(key) ? Social.state.getAsJsonArray(key) : new JsonArray();
    }

    private boolean unread(String tag) {
        for (var e : list("unread")) if (e.getAsString().equals(tag)) return true;
        return false;
    }

    static String dot(String s) {
        return switch (s) {
            case "online" -> "§a● Online";
            case "hosting", "ingame" -> L.t("§b● In game", "§b● O'yinda");
            default -> "§7● Offline";
        };
    }

    @Override
    protected void build() {
        shown = snapshot();
        int left = width / 2 - 155;
        String[] tabs = {L.t("Friends", "Do'stlar"), L.t("Search", "Qidiruv"), L.t("Groups", "Guruhlar")};
        for (int i = 0; i < 3; i++) {
            int n = i;
            button(tabs[i], left + i * 78, 20, 76, () -> open(n)).active = tab != i;
        }
        button(L.t("Profile", "Profil"), left + 234, 20, 76, () -> minecraft.setScreen(new ProfileScreen(this, null)));

        List<Row> rows = new ArrayList<>();
        int top = 46;
        if (tab == 0) {
            for (var e : list("incoming")) {
                String n = e.getAsString();
                rows.add((x, y) -> {
                    text(L.t("§eRequest: §f", "§eSo'rov: §f") + n, x, y + 6);
                    button("§a✔", x + 260, y, 24, () -> act("/accept", n));
                    button("§c✖", x + 286, y, 24, () -> act("/decline", n));
                });
            }
            for (var e : list("friends")) {
                JsonObject f = e.getAsJsonObject();
                String n = f.get("nick").getAsString(), s = f.get("status").getAsString();
                rows.add((x, y) -> {
                    image(f.get("avatar").getAsString(), x, y, 20, 20);
                    text(n, x + 24, y + 1);
                    text(dot(s), x + 24, y + 11);
                    button(L.t("Profile", "Profil"), x + 118, y, 38, () -> minecraft.setScreen(new ProfileScreen(this, f)));
                    button(unread(n) ? "§eChat!" : "Chat", x + 158, y, 40, () -> minecraft.setScreen(new ChatScreen(this, n, null)));
                    if (minecraft.getSingleplayerServer() != null && !s.equals("offline")) {
                        button(L.t("Invite", "Taklif"), x + 200, y, 84, () -> { Social.open(n, "invite"); status = L.t("Preparing invite, up to 15 seconds...", "Taklif tayyorlanyapti, 15 soniyagacha kuting..."); });
                    } else if (minecraft.level == null && s.equals("hosting")) {
                        button(L.t("Join", "Qo'shilish"), x + 200, y, 84, () -> minecraft.setScreen(new JoinScreen(this, n)));
                    }
                    button("§c✖", x + 286, y, 24, () -> minecraft.setScreen(new ConfirmDialog(this,
                            L.t("Remove " + n + " from friends?", n + " do'stlardan o'chirilsinmi?"), L.t("Your messages will be deleted too.", "Yozishmalar ham o'chadi."), () -> {
                        minecraft.setScreen(this);
                        act("/remove", n);
                    })));
                });
            }
        } else if (tab == 1) {
            box = input(box, "Nick", left, top, 225, 16);
            button(L.t("Search", "Qidirish"), left + 230, top, 80, () -> {
                JsonObject body = new JsonObject();
                body.addProperty("query", box.getValue());
                Api.send("/search", body, r -> {
                    results = r.has("results") ? r.getAsJsonArray("results") : new JsonArray();
                    status = results.isEmpty() ? L.t("Nobody found", "Hech kim topilmadi") : "";
                    refreshView();
                });
            });
            top += 24;
            for (var e : results) {
                String n = e.getAsString();
                rows.add((x, y) -> {
                    text(n, x, y + 6);
                    button(L.t("+ Add", "+ Qo'shish"), x + 230, y, 80, () -> act("/request", n));
                });
            }
        } else {
            box = input(box, L.t("Search groups...", "Guruh qidirish..."), left, top, 310, 24);
            if (search) setFocused(box);
            top += 24;
            for (var e : list("groups")) {
                JsonObject g = e.getAsJsonObject();
                String id = g.get("id").getAsString(), name = g.get("name").getAsString();
                if (!name.toLowerCase().contains(query.toLowerCase().trim())) continue;
                rows.add((x, y) -> {
                    image(g.has("avatar") ? g.get("avatar").getAsString() : "", x, y, 20, 20);
                    text("§d" + name + " §7(" + g.getAsJsonArray("members").size() + ")", x + 24, y + 6);
                    button(unread("g:" + id) ? "§eChat!" : "Chat", x + 200, y, 54, () -> minecraft.setScreen(new ChatScreen(this, name, id)));
                    button(L.t("Leave", "Chiqish"), x + 256, y, 54, () -> minecraft.setScreen(new ConfirmDialog(this,
                            L.t("Leave the group " + name + "?", name + " guruhidan chiqasizmi?"), L.t("The group chat will be removed for you.", "Guruh chati sizdan o'chadi."), () -> {
                        minecraft.setScreen(this);
                        JsonObject body = new JsonObject();
                        body.addProperty("group", id);
                        Api.send("/group_leave", body, r -> Social.poll());
                    })));
                });
            }
            button("✏", left + 314, height - 50, 20, () -> minecraft.setScreen(new NewGroupScreen(this)));
        }

        int perPage = Math.max(1, (height - 44 - top) / 24);
        int pages = Math.max(1, (rows.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        for (int i = page * perPage, y = top; i < Math.min(rows.size(), (page + 1) * perPage); i++, y += 24) {
            rows.get(i).draw(left, y);
        }
        if (pages > 1) {
            button("<", left, height - 26, 20, () -> { page = Math.max(0, page - 1); refreshView(); });
            button(">", left + 290, height - 26, 20, () -> { page++; refreshView(); });
        }
        button(L.t("Back", "Orqaga"), width / 2 - 50, height - 26, 100, this::onClose);
    }


}
