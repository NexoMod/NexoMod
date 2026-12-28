package uz.dostlar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.CompletableFuture;
import java.util.*;

/** Chatdagi rasm va GIF. */
public final class Media {
    public record Picture(List<Identifier> frames, int width, int height, int delay) {}

    private static final Map<String, Picture> CACHE = new HashMap<>();
    private static final Set<String> LOADING = new HashSet<>();

    /** Faylni o'qib, kichraytiradi (eng ko'pi 128 piksel, GIF dan 24 kadr). */
    public static JsonObject encode(Path path) throws IOException {
        if (Files.size(path) > 8_000_000) throw new IOException(L.t("File is too large", "Fayl juda katta"));
        try (ImageInputStream in = ImageIO.createImageInputStream(path.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException(L.t("Not an image", "Rasm emas"));
            ImageReader reader = readers.next();
            reader.setInput(in);
            int total = reader.getNumImages(true);
            int step = Math.max(1, (total + 23) / 24);
            boolean gif = reader.getFormatName().equalsIgnoreCase("gif");
            int delay = 100;
            BufferedImage canvas = null;
            JsonArray frames = new JsonArray();
            for (int i = 0; i < total; i++) {
                if (reader.getWidth(i) > 4000 || reader.getHeight(i) > 4000) throw new IOException(L.t("Image is too large", "Rasm juda katta"));
                BufferedImage image = reader.read(i);
                int x = 0, y = 0;
                if (gif) {
                    var root = (IIOMetadataNode) reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                    var pos = (IIOMetadataNode) root.getElementsByTagName("ImageDescriptor").item(0);
                    x = Integer.parseInt(pos.getAttribute("imageLeftPosition"));
                    y = Integer.parseInt(pos.getAttribute("imageTopPosition"));
                    var control = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
                    if (control != null) delay = Math.max(3, Integer.parseInt(control.getAttribute("delayTime"))) * 10;
                }
                if (canvas == null) canvas = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = canvas.createGraphics();
                g.drawImage(image, x, y, null);
                g.dispose();
                if (i % step == 0) frames.add(png(canvas));
            }
            JsonObject result = new JsonObject();
            result.add("frames", frames);
            result.addProperty("delay", delay * step);
            return result;
        }
    }

    private static String png(BufferedImage source) throws IOException {
        double k = Math.min(1.0, 128.0 / Math.max(source.getWidth(), source.getHeight()));
        int w = Math.max(1, (int) (source.getWidth() * k)), h = Math.max(1, (int) (source.getHeight() * k));
        BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = small.createGraphics();
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(small, "png", out);
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    /** Tayyor bo'lsa rasmni, bo'lmasa null qaytaradi va serverdan yuklaydi. */
    public static Picture get(String id) {
        Picture picture = CACHE.get(id);
        if (picture != null || !id.matches("[0-9a-f]{16}") || !LOADING.add(id)) return picture;
        JsonObject body = new JsonObject();
        body.addProperty("id", id);
        Api.send("/media", body, r -> {
            if (!r.has("frames")) {
                LOADING.remove(id);
                return;
            }
            try {
                CACHE.put(id, build(id, r.getAsJsonArray("frames"), r.get("delay").getAsInt()));
            } catch (IOException | IllegalArgumentException ignored) {
            }
        });
        return null;
    }

    private static Picture build(String id, JsonArray array, int delay) throws IOException {
                List<Identifier> frames = new ArrayList<>();
                int w = 0, h = 0;
                for (var e : array) {
                    NativeImage image = NativeImage.read(Base64.getDecoder().decode(e.getAsString()));
                    w = image.getWidth();
                    h = image.getHeight();
                    Identifier name = Identifier.fromNamespaceAndPath("nexo", "chat/" + id + "_" + frames.size());
                    Minecraft.getInstance().getTextureManager().register(name, new DynamicTexture(name::toString, image));
                    frames.add(name);
                }
                return new Picture(frames, w, h, delay);
    }

    private static Path gifDir() throws IOException {
        return Files.createDirectories(FabricLoader.getInstance().getConfigDir().resolve("dostlar-gifs"));
    }

    /** Ishlatilgan GIF ni saqlab qo'yadi. */
    public static void remember(Path file) {
        try {
            if (!file.getFileName().toString().toLowerCase().endsWith(".gif")) return;
            Path copy = gifDir().resolve(Files.size(file) + "-" + file.getFileName());
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            Files.setLastModifiedTime(copy, FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
        }
    }

    public static List<Path> saved() {
        try (var files = Files.list(gifDir())) {
            return files.sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed()).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Saqlangan GIF ning kichik ko'rinishi; tayyor bo'lmasa null. */
    public static Picture local(Path file) {
        String id = "local" + Integer.toHexString(file.toString().hashCode());
        Picture picture = CACHE.get(id);
        if (picture != null || !LOADING.add(id)) return picture;
        CompletableFuture.runAsync(() -> {
            try {
                JsonObject data = encode(file);
                Minecraft.getInstance().execute(() -> {
                    try {
                        CACHE.put(id, build(id, data.getAsJsonArray("frames"), data.get("delay").getAsInt()));
                    } catch (IOException ignored) {
                    }
                });
            } catch (Exception ignored) {
            }
        });
        return null;
    }
}
