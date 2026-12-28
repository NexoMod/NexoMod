package uz.dostlar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Burchakdagi bildirishnoma: ichida Qabul qilish va Rad etish tugmalari. */
public class RequestToast implements Toast {
    private static final int W = 160, H = 48;
    private final Social.Request request;
    private boolean done;

    RequestToast(Social.Request request) {
        this.request = request;
    }

    boolean finished() {
        return done || System.currentTimeMillis() > request.until();
    }

    @Override
    public int width() {
        return W;
    }

    @Override
    public int height() {
        return H;
    }

    @Override
    public Toast.Visibility getWantedVisibility() {
        return finished() ? Toast.Visibility.HIDE : Toast.Visibility.SHOW;
    }

    @Override
    public void update(ToastManager manager, long time) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, Font font, long time) {
        boolean free = Minecraft.getInstance().screen != null; // sichqoncha bo'shmi
        // yutuq (advancement) bildirishnomasining foni
        g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("toast/advancement"), 0, 0, W, H);
        g.text(font, request.join() ? L.t("§eJoin request", "§eQo'shilish so'rovi") : L.t("§eInvite", "§eTaklif"), 6, 4, 0xFFFFFFFF);
        g.text(font, font.plainSubstrByWidth(request.from(), W - 12), 6, 15, 0xFFFFFFFF);
        rounded(g, 4, 29, 78, 44, 0xFF2E7D32);
        rounded(g, 82, 29, 156, 44, 0xFFB03030);
        g.centeredText(font, free ? L.t("Accept", "Qabul qilish") : L.t("[Y] Accept", "[Y] Qabul"), 41, 33, 0xFFFFFFFF);
        g.centeredText(font, free ? L.t("Decline", "Rad etish") : L.t("[N] Deny", "[N] Rad"), 119, 33, 0xFFFFFFFF);
    }

    /** Uchlari dumaloqlangan to'rtburchak. */
    private static void rounded(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1 + 3, y1, x2 - 3, y1 + 1, color);
        g.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 3, color);
        g.fill(x1, y1 + 3, x2, y2 - 3, color);
        g.fill(x1 + 1, y2 - 3, x2 - 1, y2 - 1, color);
        g.fill(x1 + 3, y2 - 1, x2 - 3, y2, color);
    }

    /** Sichqoncha bildirishnoma ustidami. */
    boolean over(double x, double y) {
        return !finished() && x >= Minecraft.getInstance().getWindow().getGuiScaledWidth() - W && y >= 0 && y < H;
    }

    /** Ekran ochiq paytda sichqoncha bosilishi. true bo'lsa bosish shu yerda ishlatildi. */
    boolean click(double x, double y) {
        if (finished()) return false;
        double left = x - (Minecraft.getInstance().getWindow().getGuiScaledWidth() - W);
        if (left < 0 || y < 0 || y >= H) return false;
        if (y >= 29 && y < 44) {
            if (left >= 4 && left < 78) answer(true);
            else if (left >= 82 && left < 156) answer(false);
        }
        return true;
    }

    void answer(boolean yes) {
        if (finished()) return;
        done = true;
        if (request.join()) Social.answer(request.from(), yes);
        else if (yes) {
            String address = Social.invites.get(request.from());
            if (address != null) Social.connect(request.from(), address);
        } else Social.invites.remove(request.from());
    }
}
