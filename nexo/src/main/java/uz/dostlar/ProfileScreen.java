package uz.dostlar;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/** friend == null bo'lsa, o'z profilingiz. */
public class ProfileScreen extends BaseScreen {
    private final JsonObject friend;
    private String shown = "";
    private int ticks;

    public ProfileScreen(Screen parent, JsonObject friend) {
        super(L.t("Profile", "Profil"), parent);
        this.friend = friend;
    }

    @Override
    public void tick() {
        if (friend == null && ++ticks % 10 == 0 && !String.valueOf(Social.state.get("me")).equals(shown)) refreshView();
    }

    @Override
    protected void build() {
        shown = String.valueOf(Social.state.get("me"));
        int x = width / 2 - 100;
        JsonObject p = friend != null ? friend : Social.state.has("me") ? Social.state.getAsJsonObject("me") : null;
        button(L.t("Back", "Orqaga"), x, height - 26, 200, this::onClose);
        if (p == null) {
            status = L.t("Loading...", "Yuklanmoqda...");
            return;
        }
        if (status.startsWith(L.t("Loading", "Yuklanmoqda"))) status = "";
        image(p.get("avatar").getAsString(), width / 2 - 32, 22, 64, 64);
        centered(p.get("nick").getAsString() + (p.get("premium").getAsBoolean() ? " §6★" : ""), 92);
        String state = p.get("status").getAsString();
        centered(friend != null ? FriendsScreen.dot(state) : state.equals("offline") ? "§7offline" : "§bonline", 104);
        String bio = p.get("bio").getAsString().replace("§", "");
        if (!bio.isEmpty()) centered("§7" + bio, 118);
        if (friend != null) return;
        button(L.t("📷 Picture", "📷 Rasm tanlash"), x, 134, 99, () -> pickImage(this, "/profile_set", null));
        button(L.t("✏ Settings", "✏ Sozlamalar"), x + 101, 134, 99, () -> minecraft.setScreen(new SettingsScreen(this)));
    }

    private void centered(String s, int y) {
        text(s, width / 2 - font.width(s) / 2, y);
    }

    static void pickImage(BaseScreen screen, String path, String group) {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture.runAsync(() -> {
            String file = TinyFileDialogs.tinyfd_openFileDialog(L.t("Choose an image", "Rasm tanlang"), "", null, null, false);
            if (file == null) return;
            try {
                JsonObject body = Media.encode(Path.of(file));
                if (group != null) body.addProperty("group", group);
                mc.execute(() -> Api.send(path, body, r -> {
                    screen.status = r.has("error") ? L.t("Not saved", "Saqlanmadi") : L.t("Saved", "Saqlandi");
                    Social.poll();
                }));
            } catch (Exception e) {
                mc.execute(() -> screen.status = L.t("Could not read the image", "Rasmni o'qib bo'lmadi"));
            }
        });
    }
}
