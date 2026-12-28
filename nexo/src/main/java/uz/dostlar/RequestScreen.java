package uz.dostlar;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

/** Qo'shilish so'rovi yoki taklif uchun tugmali oyna. */
public class RequestScreen extends BaseScreen {
    private final Social.Request request;
    private Button accept, deny;
    private int ticks;

    public RequestScreen(Screen parent, Social.Request request) {
        super(request.join() ? L.t("Join request", "Qo'shilish so'rovi") : L.t("Invite", "Taklif"), parent);
        this.request = request;
    }

    @Override
    protected void build() {
        int x = width / 2, y = height / 2;
        String line = request.from() + (request.join() ? L.t(" wants to join your world", " dunyongizga qo'shilmoqchi") : L.t(" is inviting you to their world", " sizni dunyosiga taklif qilyapti"));
        text(line, x - font.width(line) / 2, y - 36);
        if (!request.text().isBlank()) text("§7" + request.text(), x - font.width(request.text()) / 2, y - 22);
        accept = button(L.t("§aAccept", "§aQabul qilish"), x - 102, y, 100, () -> {
            onClose();
            if (request.join()) Social.answer(request.from(), true);
            else {
                String address = Social.invites.get(request.from());
                if (address != null) Social.connect(request.from(), address);
            }
        });
        deny = button(L.t("§cDecline", "§cRad etish"), x + 2, y, 100, () -> {
            if (request.join()) Social.answer(request.from(), false);
            else Social.invites.remove(request.from());
            onClose();
        });
        // tasodifan bosib yubormaslik uchun tugmalar biroz kechikib yonadi
        accept.active = deny.active = ticks > 10;
    }

    @Override
    public void tick() {
        if (++ticks == 11) accept.active = deny.active = true;
        if (System.currentTimeMillis() > request.until()) onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
