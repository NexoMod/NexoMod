package uz.dostlar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

public class NewGroupScreen extends BaseScreen {
    private final List<String> picked = new ArrayList<>();
    private EditBox box;
    private int page;

    public NewGroupScreen(Screen parent) {
        super(L.t("New group", "Yangi guruh"), parent);
    }

    @Override
    protected void build() {
        int x = width / 2 - 100;
        box = input(box, L.t("Group name", "Guruh nomi"), x, 24, 200, 24);
        List<String> friends = new ArrayList<>();
        if (Social.state.has("friends"))
            for (var e : Social.state.getAsJsonArray("friends")) friends.add(e.getAsJsonObject().get("nick").getAsString());
        int per = Math.max(1, (height - 104) / 22);
        int pages = Math.max(1, (friends.size() + per - 1) / per);
        page = Math.floorMod(page, pages);
        for (int i = page * per, y = 48; i < Math.min(friends.size(), (page + 1) * per); i++, y += 22) {
            String n = friends.get(i);
            button((picked.contains(n) ? "§a✔ " : "") + n, x, y, 200, () -> {
                if (!picked.remove(n)) picked.add(n);
                refreshView();
            });
        }
        if (pages > 1) button(">", x + 204, 48, 20, () -> { page++; refreshView(); });
        button(L.t("Create", "Yaratish"), x, height - 50, 200, this::create);
        button(L.t("Back", "Orqaga"), x, height - 26, 200, this::onClose);
    }

    private void create() {
        JsonObject body = new JsonObject();
        body.addProperty("name", box.getValue());
        JsonArray members = new JsonArray();
        picked.forEach(members::add);
        body.add("members", members);
        Api.send("/group_create", body, r -> {
            if (r.has("error")) {
                status = L.t("Enter a name and pick friends", "Nom yozing va do'st tanlang");
                return;
            }
            Social.poll();
            onClose();
        });
    }
}
