package uz.dostlar;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Akkauntni o'chirishni tasdiqlash. */
public class DeleteScreen extends BaseScreen {
    private final boolean premium;
    private EditBox password;
    private boolean busy;

    public DeleteScreen(Screen parent, boolean premium) {
        super(L.t("Delete account", "Akkauntni o'chirish"), parent);
        this.premium = premium;
    }

    @Override
    protected void build() {
        int x = width / 2 - 100;
        text(L.t("Your account will be permanently deleted.", "Akkaunt butunlay o'chadi."), x, 40);
        text(L.t("This cannot be undone.", "Uni qaytarib bo'lmaydi."), x, 52);
        if (!premium) {
            password = input(password, L.t("Password", "Parol"), x, 70, 200, 64);
            password.addFormatter((s, i) -> FormattedCharSequence.forward("*".repeat(s.length()), Style.EMPTY));
        }
        button(L.t("Yes, delete it", "Ha, o'chirilsin"), x, 100, 200, this::delete);
        button(L.t("Cancel", "Bekor qilish"), x, 124, 200, this::onClose);
    }

    private void delete() {
        if (busy) return;
        busy = true;
        JsonObject body = new JsonObject();
        if (!premium) body.addProperty("password", password.getValue());
        status = L.t("Deleting...", "O'chirilmoqda...");
        Api.send("/account_delete", body, r -> {
            busy = false;
            if (r.has("ok")) {
                Social.logout();
                minecraft.setScreen(new TitleScreen());
                Social.toast("Nexo", L.t("Account deleted", "Akkaunt o'chirildi"));
                return;
            }
            String error = r.has("error") ? r.get("error").getAsString() : "";
            status = switch (error) {
                case "wrong_password" -> L.t("Wrong password", "Parol noto'g'ri");
                case "wait" -> L.t("Wait a moment and try again", "Biroz kutib, qayta urinib ko'ring");
                default -> L.t("Could not delete", "O'chirilmadi");
            };
        });
    }
}
