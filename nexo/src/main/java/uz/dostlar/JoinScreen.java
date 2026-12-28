package uz.dostlar;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

public class JoinScreen extends BaseScreen {
    private final String nick;
    private EditBox box;

    public JoinScreen(Screen parent, String nick) {
        super(L.t("Request to " + nick, nick + " ga so'rov"), parent);
        this.nick = nick;
    }

    @Override
    protected void build() {
        int x = width / 2 - 100;
        box = input(box, L.t("Message (optional)", "Xabar (ixtiyoriy)"), x, height / 2 - 24, 200, 100);
        button(L.t("Send", "Yuborish"), x, height / 2, 200, () -> {
            Social.askJoin(nick, box.getValue().trim());
            onClose();
        });
        button(L.t("Back", "Orqaga"), x, height - 26, 200, this::onClose);
    }
}
