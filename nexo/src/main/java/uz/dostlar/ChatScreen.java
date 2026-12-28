package uz.dostlar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Do'st (group == null) yoki guruh bilan yozishma. */
public class ChatScreen extends BaseScreen {
    private final String name, group;
    private JsonObject data = new JsonObject();
    private EditBox box;
    private String selected, typedBefore = "", last = "";
    private long typedAt;
    private int panel, category, page, scroll, ticks; // panel: 1 GIF, 2 emoji, 3 sovg'a
    private record Thumb(Path file, int x, int y) {}
    private final List<Thumb> thumbs = new ArrayList<>();

    public ChatScreen(Screen parent, String name, String group) {
        super("Chat: " + name, parent);
        this.name = name;
        this.group = group;
    }

    boolean isChat(String tag) {
        return tag.equalsIgnoreCase(group == null ? name : "g:" + group);
    }

    private JsonObject body() {
        JsonObject b = new JsonObject();
        if (group == null) b.addProperty("to", name);
        else b.addProperty("group", group);
        return b;
    }

    private void call(String path, JsonObject b) {
        Api.send(path, b, r -> {
            if (!r.has("messages")) {
                status = L.t("Server: request failed", "Server: bajarilmadi");
                return;
            }
            data = r;
            String now = r.get("messages") + "" + r.get("pinned");
            if (!now.equals(last)) {
                last = now;
                refreshView();
            }
        });
    }

    private void poll() {
        JsonObject b = body();
        b.addProperty("typing", System.currentTimeMillis() - typedAt < 3000);
        call("/chat", b);
    }

    @Override
    protected void init() {
        super.init();
        poll();
    }

    @Override
    public void tick() {
        if (box != null && !box.getValue().equals(typedBefore)) {
            typedBefore = box.getValue();
            if (!typedBefore.isEmpty()) typedAt = System.currentTimeMillis();
        }
        if (++ticks % 80 == 0) poll();
    }

    @Override
    protected void build() {
        thumbs.clear();
        drawTitle = false;
        String head = "Chat: " + name + " ⚙";
        int w = font.width(head) + 16;
        button(head, width / 2 - w / 2, 0, w, () -> minecraft.setScreen(new ChatSettingsScreen(this, name, group)));
        int left = width / 2 - 160;
        int inputY = height - 94, toolY = height - 70;

        box = input(box, L.t("Type a message...", "Xabar yozing..."), left, inputY, 250, 200);
        setFocused(box);
        button(L.t("Send", "Yuborish"), left + 254, inputY, 66, this::submit);

        if (selected != null) {
            String[] reactions = {"❤", "👍", "😂", "🔥"};
            for (int i = 0; i < 4; i++) {
                String e = reactions[i];
                button(e, left + i * 26, toolY, 24, () -> onMessage("/react", e));
            }
            button("Pin", left + 110, toolY, 50, () -> onMessage("/pin", ""));
            button("✖", left + 164, toolY, 24, () -> { selected = null; refreshView(); });
        } else {
            button("GIF", left, toolY, 34, () -> toggle(1));
            button("😀", left + 36, toolY, 24, () -> toggle(2));
            button("🎁", left + 62, toolY, 24, () -> toggle(3));
            button(L.t("Shot", "Skrin"), left + 88, toolY, 44, this::screenshot);
            button(Voice.recording() ? L.t("§c■ Stop", "§c■ To'xtatish") : L.t("🎤 Voice", "🎤 Ovoz"), left + 134, toolY, 80, this::voice);
            button(L.t("Image", "Rasm"), left + 216, toolY, 44, this::choose);
        }
        button(L.t("Back", "Orqaga"), width / 2 - 50, height - 26, 100, this::onClose);

        if (panel == 1) gifs(left, 22, inputY - 4);
        else if (panel == 2) emojis(left, 22, inputY - 4);
        else if (panel == 3) gifts(left, inputY - 26);
        else messages(left, 32, inputY - 14);
    }

    private void messages(int left, int top, int bottom) {
        if (!data.has("messages")) return;
        String pin = data.get("pinned").getAsString().replace("§", "");
        if (!pin.isEmpty()) text("§6Pin: " + font.plainSubstrByWidth(pin, 290), left, 20);
        JsonArray list = data.getAsJsonArray("messages");
        scroll = Math.max(0, Math.min(scroll, list.size() - 1));
        int y = bottom;
        for (int i = list.size() - 1 - scroll; i >= 0; i--) {
            JsonObject m = list.get(i).getAsJsonObject();
            String kind = m.get("kind").getAsString(), id = m.get("id").getAsString();
            String from = m.get("from").getAsString(), message = m.get("text").getAsString().replace("§", "");
            String color = from.equalsIgnoreCase(minecraft.getUser().getName()) ? "§a" : "§b";
            if (kind.equals("gift")) message = L.t("§d🎁 gift: ", "§d🎁 sovg'a: ") + message;
            if (kind.equals("voice")) message = L.t("§7voice message", "§7ovozli xabar");
            if (kind.equals("image")) message = "";

            StringBuilder reactions = new StringBuilder();
            for (var r : m.getAsJsonObject("reactions").entrySet())
                reactions.append(r.getKey()).append(r.getValue().getAsJsonArray().size()).append("  ");

            // uzun matnni qatorlarga bo'lish
            List<String> lines = new ArrayList<>();
            String rest = color + from + ": §f" + message;
            while (!rest.isEmpty()) {
                String part = font.plainSubstrByWidth(rest, 290);
                if (part.isEmpty()) part = rest;
                lines.add(lines.isEmpty() ? part : "§f" + part);
                rest = rest.substring(part.length());
            }
            int extra = kind.equals("image") ? 58 : kind.equals("voice") ? 22 : 0;
            int h = lines.size() * 11 + extra + (reactions.isEmpty() ? 0 : 11) + 4;
            if (y - h < top) break;
            y -= h;
            int line = y;
            for (String s : lines) {
                text(s, left, line);
                line += 11;
            }
            if (kind.equals("image")) image(m.get("media").getAsString(), left, line, 100, 56);
            if (kind.equals("voice")) {
                String media = m.get("media").getAsString();
                button(L.t("▶ Play", "▶ Tinglash"), left, line, 80, () -> play(media));
            }
            if (!reactions.isEmpty()) text(reactions.toString(), left, line + extra);
            addRenderableWidget(Button.builder(Component.literal("+"), b -> { selected = id; refreshView(); })
                    .bounds(left + 302, y, 16, 12).build());
        }
    }

    private void onMessage(String path, String emoji) {
        JsonObject b = body();
        b.addProperty("msg", selected);
        b.addProperty("emoji", emoji);
        selected = null;
        call(path, b);
        refreshView();
    }

    private void send(String kind, String text) {
        JsonObject b = body();
        b.addProperty("kind", kind);
        b.addProperty("text", text);
        call("/chat_send", b);
    }

    private void submit() {
        String text = box.getValue().trim();
        if (text.isEmpty()) return;
        box.setValue("");
        typedAt = 0;
        send("text", text);
    }

    private void toggle(int which) {
        panel = panel == which ? 0 : which;
        page = 0;
        refreshView();
    }

    private void gifts(int left, int y) {
        String[] items = {"🌹", "🍰", "💎", "👑", "🍕", "⭐", "⚽", "🎂"};
        for (int i = 0; i < items.length; i++) {
            String g = items[i];
            button(g, left + i * 26, y, 24, () -> { panel = 0; send("gift", g); refreshView(); });
        }
    }

    private void emojis(int left, int top, int end) {
        for (int i = 0; i < Emojis.ICONS.length; i++) {
            int n = i;
            button(Emojis.ICONS[i], left + i * 26, top, 24, () -> { category = n; page = 0; refreshView(); });
        }
        int[] codes = Emojis.SETS[category].codePoints().toArray();
        int per = 16 * Math.max(1, (end - top - 24) / 20);
        int pages = Math.max(1, (codes.length + per - 1) / per);
        page = Math.floorMod(page, pages);
        if (pages > 1) button((page + 1) + "/" + pages + " >", left + 260, top, 56, () -> { page++; refreshView(); });
        for (int i = page * per, n = 0; i < Math.min(codes.length, (page + 1) * per); i++, n++) {
            String e = Character.toString(codes[i]);
            button(e, left + (n % 16) * 20, top + 24 + (n / 16) * 20, 19, () -> box.insertText(e));
        }
    }

    private void gifs(int left, int top, int end) {
        button(L.t("+ Pick a GIF", "+ GIF tanlash"), left, top, 120, this::choose);
        List<Path> saved = Media.saved();
        int per = 5 * Math.max(1, (end - top - 24) / 46);
        int pages = Math.max(1, (saved.size() + per - 1) / per);
        page = Math.floorMod(page, pages);
        if (pages > 1) button((page + 1) + "/" + pages + " >", left + 260, top, 56, () -> { page++; refreshView(); });
        for (int i = page * per, n = 0; i < Math.min(saved.size(), (page + 1) * per); i++, n++) {
            Path file = saved.get(i);
            int x = left + (n % 5) * 64, y = top + 24 + (n / 5) * 46;
            thumbs.add(new Thumb(file, x, y));
            addRenderableWidget(Button.builder(Component.empty(), b -> { panel = 0; sendImage(file); refreshView(); })
                    .bounds(x, y, 62, 44).build());
        }
    }

    private void choose() {
        CompletableFuture.runAsync(() -> {
            String file = TinyFileDialogs.tinyfd_openFileDialog(L.t("Image or GIF", "Rasm yoki GIF"), "", null, null, false);
            if (file != null) minecraft.execute(() -> sendImage(Path.of(file)));
        });
    }

    /** Oxirgi F2 skrinshotini yuboradi. */
    private void screenshot() {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("screenshots");
        try (var files = Files.list(dir)) {
            var newest = files.filter(p -> p.toString().endsWith(".png"))
                    .max(Comparator.comparingLong((Path p) -> p.toFile().lastModified()));
            if (newest.isPresent()) sendImage(newest.get());
            else status = L.t("Take a screenshot with F2 first", "Avval F2 bilan skrinshot oling");
        } catch (IOException e) {
            status = L.t("Take a screenshot with F2 first", "Avval F2 bilan skrinshot oling");
        }
    }

    private void sendImage(Path file) {
        status = L.t("Sending...", "Yuborilmoqda...");
        CompletableFuture.runAsync(() -> {
            try {
                JsonObject image = Media.encode(file);
                Media.remember(file);
                minecraft.execute(() -> {
                    JsonObject b = body();
                    b.addProperty("kind", "image");
                    b.add("frames", image.get("frames"));
                    b.add("delay", image.get("delay"));
                    status = "";
                    call("/chat_send", b);
                });
            } catch (Exception e) {
                minecraft.execute(() -> status = L.t("Could not read the image", "Rasmni o'qib bo'lmadi"));
            }
        });
    }

    private void voice() {
        if (Voice.recording()) {
            Voice.stop();
            return;
        }
        status = L.t("Recording (up to 10 seconds)...", "Yozilmoqda (10 soniyagacha)...");
        Voice.record(audio -> minecraft.execute(() -> {
            JsonObject b = body();
            b.addProperty("kind", "voice");
            b.addProperty("audio", audio);
            status = "";
            call("/chat_send", b);
            refreshView();
        }), () -> minecraft.execute(() -> {
            status = L.t("Microphone not found", "Mikrofon topilmadi");
            refreshView();
        }));
        refreshView();
    }

    private void play(String media) {
        JsonObject b = new JsonObject();
        b.addProperty("id", media);
        Api.send("/media", b, r -> {
            if (r.has("audio")) Voice.play(r.get("audio").getAsString());
        });
    }

    @Override
    public void onClose() {
        Voice.stop();
        super.onClose();
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (!paths.isEmpty()) sendImage(paths.getFirst());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 257 || event.key() == 335) {
            submit();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        scroll += (int) Math.signum(sy);
        refreshView();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        for (Thumb t : thumbs) {
            Media.Picture p = Media.local(t.file());
            if (p == null) continue;
            float k = Math.min(58f / p.width(), 40f / p.height());
            int w = Math.max(1, (int) (p.width() * k)), h = Math.max(1, (int) (p.height() * k));
            var frame = p.frames().get((int) (System.currentTimeMillis() / p.delay() % p.frames().size()));
            graphics.blit(RenderPipelines.GUI_TEXTURED, frame, t.x() + 2, t.y() + 2, 0, 0, w, h, w, h);
        }
        if (panel == 0 && data.has("typing") && !data.getAsJsonArray("typing").isEmpty()) {
            String who = data.getAsJsonArray("typing").get(0).getAsString();
            graphics.text(font, "§7" + who + L.t(" is typing...", " yozyapti..."), width / 2 - 160, height - 105, 0xFFFFFFFF);
        }
    }
}
