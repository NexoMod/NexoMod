package uz.dostlar;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Chat sozlamalari: do'st yoki guruh. */
public class ChatSettingsScreen extends BaseScreen {
    private final ChatScreen chat;
    private final String name, group;
    private boolean adding;
    private int page, ticks;
    private String shown = "";

    public ChatSettingsScreen(ChatScreen chat, String name, String group) {
        super(L.t("Chat settings", "Chat sozlamalari"), chat);
        this.chat = chat;
        this.name = name;
        this.group = group;
    }

    private JsonObject find(String list, String key, String value) {
        if (Social.state.has(list))
            for (var e : Social.state.getAsJsonArray(list))
                if (e.getAsJsonObject().get(key).getAsString().equals(value)) return e.getAsJsonObject();
        return null;
    }

    private void act(String path, String target) {
        JsonObject body = new JsonObject();
        if (group != null) body.addProperty("group", group);
        body.addProperty("target", target);
        Api.send(path, body, r -> {
            status = r.has("error") ? L.t("Failed", "Bajarilmadi") : "";
            Social.poll();
        });
    }

    private void confirm(String question, String detail, Runnable yes) {
        minecraft.setScreen(new ConfirmDialog(this, question, detail, yes));
    }

    @Override
    public void tick() {
        if (++ticks % 10 == 0 && !String.valueOf(Social.state.get("groups")).equals(shown)) refreshView();
    }

    @Override
    protected void build() {
        shown = String.valueOf(Social.state.get("groups"));
        int x = width / 2 - 100;
        button(L.t("Back", "Orqaga"), x, height - 26, 200, this::onClose);
        JsonObject info = group == null ? find("friends", "nick", name) : find("groups", "id", group);
        if (info == null) {
            status = L.t("No info found", "Ma'lumot topilmadi");
            return;
        }
        if (info.has("avatar")) image(info.get("avatar").getAsString(), width / 2 - 20, 22, 40, 40);
        text(name, width / 2 - font.width(name) / 2, 66);
        if (group == null) {
            button(L.t("§cRemove friend", "§cDo'stni o'chirish"), x, 90, 200, () -> confirm(L.t("Remove " + name + " from friends?", name + " do'stlardan o'chirilsinmi?"),
                    L.t("Your messages will be deleted too.", "Yozishmalar ham o'chadi."), () -> {
                        act("/remove", name);
                        minecraft.setScreen(chat.parent);
                    }));
            return;
        }
        String me = minecraft.getUser().getName();
        boolean admin = info.get("admin").getAsString().equalsIgnoreCase(me);
        List<String> members = new ArrayList<>();
        for (var e : info.getAsJsonArray("members")) members.add(e.getAsString());
        if (admin) {
            button(L.t("Choose picture", "Rasm tanlash"), x, 78, 99, () -> ProfileScreen.pickImage(this, "/group_avatar", group));
            button(adding ? L.t("Members", "A'zolar") : L.t("Add member", "A'zo qo'shish"), x + 101, 78, 99, () -> { adding = !adding; page = 0; refreshView(); });
        }
        List<String> rows = new ArrayList<>(members);
        if (adding && admin) {
            rows.clear();
            if (Social.state.has("friends"))
                for (var e : Social.state.getAsJsonArray("friends")) {
                    String n = e.getAsJsonObject().get("nick").getAsString();
                    if (!members.contains(n)) rows.add(n);
                }
        }
        int top = 102, per = Math.max(1, (height - 52 - top) / 22);
        int pages = Math.max(1, (rows.size() + per - 1) / per);
        page = Math.floorMod(page, pages);
        for (int i = page * per, y = top; i < Math.min(rows.size(), (page + 1) * per); i++, y += 22) {
            String n = rows.get(i);
            text(n + (n.equalsIgnoreCase(info.get("admin").getAsString()) ? " §6(admin)" : ""), x, y + 6);
            if (admin && adding) button("+", x + 176, y, 24, () -> act("/group_add", n));
            else if (admin && !n.equalsIgnoreCase(me))
                button("§c✖", x + 176, y, 24, () -> confirm(L.t("Remove " + n + " from the group?", n + " guruhdan chiqarilsinmi?"), "", () -> {
                    minecraft.setScreen(this);
                    act("/group_kick", n);
                }));
        }
        if (pages > 1) button(">", x + 204, top, 20, () -> { page++; refreshView(); });
        button(L.t("§cLeave group", "§cGuruhdan chiqish"), x, height - 50, 200, () -> confirm(L.t("Leave the group " + name + "?", name + " guruhidan chiqasizmi?"),
                L.t("The group chat will be removed for you.", "Guruh chati sizdan o'chadi."), () -> {
                    act("/group_leave", "");
                    minecraft.setScreen(chat.parent);
                }));
    }
}
