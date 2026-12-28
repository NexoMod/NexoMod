package uz.dostlar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.Consumer;

public final class Api {
    private static final String URL = url();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    /** config/nexo-server.txt bo'lsa o'sha, bo'lmasa jar ichidagi nexo-url.txt. */
    private static String url() {
        try {
            Path file = FabricLoader.getInstance().getConfigDir().resolve("nexo-server.txt");
            if (Files.exists(file)) return Files.readString(file).trim();
            try (var in = Api.class.getResourceAsStream("/nexo-url.txt")) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim().replaceAll("/+$", "");
            }
        } catch (IOException e) {
            return "http://localhost:8080";
        }
    }

    private static String token;

    private static Path sessionFile() {
        String nick = Minecraft.getInstance().getUser().getName().toLowerCase();
        return FabricLoader.getInstance().getConfigDir().resolve("nexo-" + nick + ".session");
    }

    public static boolean loggedIn() {
        if (token == null) {
            try {
                token = Files.readString(sessionFile()).trim();
            } catch (IOException e) {
                token = "";
            }
        }
        return !token.isEmpty();
    }

    public static void setToken(String value) {
        token = value;
        try {
            if (value.isEmpty()) Files.deleteIfExists(sessionFile());
            else Files.writeString(sessionFile(), value);
        } catch (IOException ignored) {
        }
    }

    /** Javob o'yin oqimida qaytadi. Xato bo'lsa JSON ichida "error" bo'ladi. */
    public static void send(String path, JsonObject body, Consumer<JsonObject> callback) {
        Minecraft mc = Minecraft.getInstance();
        JsonObject json = body == null ? new JsonObject() : body;
        loggedIn();
        json.addProperty("nick", mc.getUser().getName());
        json.addProperty("token", token);
        HttpRequest request = HttpRequest.newBuilder(URI.create(URL + path))
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString(json.toString()))
                .build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(r -> JsonParser.parseString(r.body()).getAsJsonObject())
                .exceptionally(e -> {
                    JsonObject error = new JsonObject();
                    error.addProperty("error", "server_yoq");
                    return error;
                })
                .thenAccept(result -> {
                    if (callback != null) mc.execute(() -> callback.accept(result));
                });
    }
}
