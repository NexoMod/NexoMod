package uz.dostlar;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;

public class ConfirmDialog extends BaseScreen {
    private final String question, detail;
    private final Runnable yes;

    public ConfirmDialog(Screen parent, String question, String detail, Runnable yes) {
        super(L.t("Confirm", "Tasdiqlash"), parent);
        this.question = question;
        this.detail = detail;
        this.yes = yes;
    }

    @Override
    protected void build() {
        int x = width / 2;
        text(question, x - font.width(question) / 2, height / 2 - 36);
        text("§7" + detail, x - font.width(detail) / 2, height / 2 - 22);
        button(L.t("§cYes", "§cHa"), x - 102, height / 2, 100, yes);
        button(L.t("No", "Yo'q"), x + 2, height / 2, 100, this::onClose);
    }
}
