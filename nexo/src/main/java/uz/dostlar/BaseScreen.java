package uz.dostlar;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Umumiy tugma, matn va rasm yordamchilari. */
abstract class BaseScreen extends Screen {
    protected final Screen parent;
    protected String status = "";
    protected boolean drawTitle = true;
    private record Text(String text, int x, int y) {}
    private record Image(String id, int x, int y, int w, int h) {}
    private final List<Text> texts = new ArrayList<>();
    private final List<Image> images = new ArrayList<>();

    BaseScreen(String title, Screen parent) {
        super(Component.literal(title));
        this.parent = parent;
    }

    @Override
    protected void init() {
        build();
    }

    protected abstract void build();

    protected void refreshView() {
        clearWidgets();
        texts.clear();
        images.clear();
        build();
    }

    @Override
    protected void rebuildWidgets() {
        texts.clear();
        images.clear();
        super.rebuildWidgets();
    }

    protected Button button(String text, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    protected EditBox input(EditBox old, String hint, int x, int y, int w, int max) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.literal(hint));
        box.setMaxLength(max);
        box.setHint(Component.literal(hint));
        if (old != null) box.setValue(old.getValue());
        return addRenderableWidget(box);
    }

    protected void text(String text, int x, int y) {
        texts.add(new Text(text, x, y));
    }

    protected void image(String id, int x, int y, int w, int h) {
        images.add(new Image(id, x, y, w, h));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // video sozlamalaridagidek qoraytirilgan o'rta qism (matn yaxshi ko'rinsin)
        graphics.fill(0, 18, width, height - 30, 0xA8000000);
        graphics.fill(0, 17, width, 18, 0x60FFFFFF);
        graphics.fill(0, height - 30, width, height - 29, 0x60FFFFFF);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        if (drawTitle) graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        for (Text t : texts) graphics.text(font, t.text(), t.x(), t.y(), 0xFFFFFFFF);
        for (Image i : images) {
            Media.Picture p = i.id().isEmpty() ? null : Media.get(i.id());
            if (p == null) continue;
            float k = Math.min((float) i.w() / p.width(), (float) i.h() / p.height());
            int w = Math.max(1, (int) (p.width() * k)), h = Math.max(1, (int) (p.height() * k));
            var frame = p.frames().get((int) (System.currentTimeMillis() / p.delay() % p.frames().size()));
            graphics.blit(RenderPipelines.GUI_TEXTURED, frame, i.x(), i.y(), 0, 0, w, h, w, h);
        }
        graphics.centeredText(font, status, width / 2, height - 38, 0xFFFFFFFF);
    }
}
