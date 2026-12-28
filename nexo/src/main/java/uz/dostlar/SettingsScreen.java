package uz.dostlar;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

public class SettingsScreen extends BaseScreen {
    private EditBox bio;
    private Boolean online;

    public SettingsScreen(Screen parent) {
        super(L.t("Settings", "Sozlamalar"), parent);
    }

    @Override
    protected void build() {
        int x = width / 2 - 100;
        button(L.t("Back", "Orqaga"), x, height - 26, 200, this::onClose);
        JsonObject me = Social.state.getAsJsonObject("me");
        if (online == null) online = !me.get("status").getAsString().equals("offline");
        boolean first = bio == null;
        bio = input(bio, L.t("Write a bio...", "Bio yozing..."), x, 40, 200, 100);
        if (first) bio.setValue(me.get("bio").getAsString());
        button(L.t("Save bio", "Bio ni saqlash"), x, 64, 200, () -> save("bio", bio.getValue()));
        button("Status: " + (online ? "§aOnline" : "§7Offline"), x, 92, 200, () -> {
            online = !online;
            save("status", online ? "online" : "offline");
            refreshView();
        });
        button(L.t("Message notifications: ", "Xabar bildirishnomasi: ") + (Social.notifications() ? L.t("§aOn", "§aYoniq") : L.t("§7Off", "§7O'chiq")), x, 116, 200, () -> {
            Social.setNotifications(!Social.notifications());
            refreshView();
        });
        button("Language: " + L.t("English", "O'zbekcha"), x, 140, 200, () -> {
            L.toggle();
            minecraft.setScreen(new SettingsScreen(parent)); // sarlavha ham yangilansin
        });
        button(L.t("§cDelete account", "§cAkkauntni o'chirish"), x, 168, 200,
                () -> minecraft.setScreen(new DeleteScreen(this, me.get("premium").getAsBoolean())));
    }

    private void save(String key, String value) {
        JsonObject body = new JsonObject();
        body.addProperty(key, value);
        Api.send("/profile_set", body, r -> {
            status = r.has("error") ? L.t("Not saved", "Saqlanmadi") : L.t("Saved", "Saqlandi");
            Social.poll();
        });
    }
}
