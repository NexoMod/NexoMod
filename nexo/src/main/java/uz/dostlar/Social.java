package uz.dostlar;

import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.HttpUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Join so'rovlari, takliflar va dunyoni ochish. */
public final class Social {
    public static JsonObject state = new JsonObject();
    public static final Map<String, String> invites = new LinkedHashMap<>(); // nick -> manzil
    private static final Map<String, Long> asked = new HashMap<>();   // men so'ragan dunyolar
    private static final Map<String, Long> waiting = new HashMap<>(); // menga so'rov yuborganlar
    public static final Map<String, Long> allowed = new ConcurrentHashMap<>();
    public static volatile IntegratedServer opened; // mod LAN ga ochgan server

    /** Ekranda ko'rsatilishi kerak bo'lgan so'rov va takliflar. */
    public record Request(String from, boolean join, String text, long until) {}
    public static final Deque<Request> pending = new ArrayDeque<>();

    private static Path offFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("nexo-xabar-ochiq-emas");
    }

    public static boolean notifications() {
        return !Files.exists(offFile());
    }

    public static void setNotifications(boolean on) {
        try {
            if (on) Files.deleteIfExists(offFile());
            else Files.writeString(offFile(), "");
        } catch (IOException ignored) {
        }
    }

    public static RequestToast current;

    private static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
    }

    private static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
    }

    /** Chap tugma bildirishnoma ustida bosildimi. true bo'lsa bosish orqaga o'tmaydi. */
    public static boolean toastClick() {
        return current != null && Minecraft.getInstance().screen != null && current.click(mouseX(), mouseY());
    }

    /** Sichqoncha bildirishnoma ustida bo'lsa, orqadagi tugmalar yonmasligi kerak. */
    public static boolean toastHover() {
        return current != null && Minecraft.getInstance().screen != null && current.over(mouseX(), mouseY());
    }

    /** Navbatdagi so'rovni burchakdagi bildirishnomada ko'rsatadi. */
    public static void showPending(Minecraft mc) {
        if (current != null && !current.finished()) return;
        current = null;
        pending.removeIf(r -> r.until() < System.currentTimeMillis());
        if (pending.isEmpty()) return;
        mc.getToastManager().clear(); // eng tepada tursin, tugmalar joyi aniq bo'lsin
        current = new RequestToast(pending.poll());
        mc.getToastManager().addToast(current);
    }

    public static void ding() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f));
    }

    public static boolean isFriend(String name) {
        if (!state.has("friends")) return false;
        for (var e : state.getAsJsonArray("friends")) {
            if (e.getAsJsonObject().get("nick").getAsString().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static boolean checking, prompted;

    /** O'yin ochilganda: premium jimgina kiradi, cracked uchun oyna o'zi ochiladi. */
    public static void autoLogin() {
        Minecraft mc = Minecraft.getInstance();
        if (checking || Api.loggedIn() || !(mc.screen instanceof TitleScreen)) return;
        checking = true;
        Api.send("/auth/status", null, st -> {
            if (!st.has("premium")) { // server o'chiq: keyinroq qayta urinadi
                checking = false;
                return;
            }
            if (!st.get("premium").getAsBoolean()) {
                checking = false;
                prompt();
                return;
            }
            premiumLogin(ok -> {
                checking = false;
                if (!ok) prompt();
            });
        });
    }

    private static void prompt() {
        Minecraft mc = Minecraft.getInstance();
        if (!prompted && mc.screen instanceof TitleScreen) {
            prompted = true;
            mc.setScreen(new LoginScreen(mc.screen));
        }
    }

    /** Mojang orqali tasdiqlaydi. Sessiya tokeni faqat Mojang ga yuboriladi. */
    public static void premiumLogin(Consumer<Boolean> done) {
        Api.send("/auth/challenge", null, c -> {
            if (!c.has("serverId")) {
                done.accept(false);
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            var user = mc.getUser();
            try {
                mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(),
                        c.get("serverId").getAsString());
            } catch (Exception e) {
                done.accept(false);
                return;
            }
            Api.send("/auth/premium", null, r -> {
                if (r.has("token")) {
                    Api.setToken(r.get("token").getAsString());
                    poll();
                }
                done.accept(r.has("token"));
            });
        });
    }

    /** Akkaunt o'chirilgandan keyin mahalliy ma'lumotlarni tozalaydi. */
    public static void logout() {
        Api.setToken("");
        state = new JsonObject();
        invites.clear();
        pending.clear();
    }

    public static void openMenu(Screen parent) {
        Minecraft.getInstance().setScreen(Api.loggedIn() ? new FriendsScreen(parent) : new LoginScreen(parent));
    }

    public static void poll() {
        Minecraft mc = Minecraft.getInstance();
        if (!Api.loggedIn()) return;
        JsonObject body = new JsonObject();
        body.addProperty("hosting", mc.getSingleplayerServer() != null);
        body.addProperty("ingame", mc.level != null);
        Api.send("/state", body, s -> {
            if (s.has("error")) {
                if (s.get("error").getAsString().equals("not_auth")) Api.setToken("");
                return;
            }
            state = s;
            for (var e : s.getAsJsonArray("events")) handle(e.getAsJsonObject());
        });
    }

    private static void handle(JsonObject e) {
        Minecraft mc = Minecraft.getInstance();
        String from = e.get("from").getAsString(), address = e.get("address").getAsString();
        System.out.println("[Nexo] keldi: " + e.get("type").getAsString() + " <- " + from);
        switch (e.get("type").getAsString()) {
            case "msg" -> {
                boolean group = e.has("group") && !e.get("group").getAsString().isEmpty();
                String chat = group ? e.get("group").getAsString() : from;
                if (!notifications() || mc.screen instanceof ChatScreen c && c.isChat(e.get("tag").getAsString())) return;
                String text = e.get("text").getAsString().replace("§", "");
                SystemToast.add(mc.getToastManager(), new SystemToast.SystemToastId(5000L),
                        Component.literal(group ? chat + " · " + from : from), Component.literal(text));
                ding();
            }
            case "join" -> {
                if (mc.getSingleplayerServer() == null || mc.player == null) {
                    send(from, "deny", "");
                    return;
                }
                waiting.put(from, System.currentTimeMillis());
                ding();
                String text = e.has("text") ? e.get("text").getAsString().replace("§", "") : "";
                String shown = text.isBlank() ? from + L.t(" wants to join your world", " dunyongizga qo'shilmoqchi") : from + ": " + text;
                pending.removeIf(r -> r.join() && r.from().equals(from));
                pending.add(new Request(from, true, text, System.currentTimeMillis() + 30_000));
                MutableComponent line = Component.literal("§e" + shown + "  ")
                        .append(click(L.t("[Accept]", "[Qabul qilish]"), 0x55FF55, "/nexo qabul " + from))
                        .append("  ")
                        .append(click(L.t("[Decline]", "[Rad etish]"), 0xFF5555, "/nexo rad " + from));
                mc.player.sendSystemMessage(line);
            }
            case "invite" -> {
                invites.put(from, address);
                pending.removeIf(r -> !r.join() && r.from().equals(from));
                pending.add(new Request(from, false, "", System.currentTimeMillis() + 90_000));
                ding();
                if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§e" + from + L.t(" is inviting you to their world.", " dunyosiga taklif qilyapti.")));
            }
            case "accept" -> {
                Long time = asked.remove(from);
                if (time != null && System.currentTimeMillis() - time < 50_000) connect(from, address);
            }
            case "deny" -> {
                if (asked.remove(from) != null) toast(L.t("Declined", "Rad etildi"), from);
            }
        }
    }

    private static Component click(String text, int color, String command) {
        return Component.literal(text).withStyle(s -> s.withColor(color).withBold(true).withClickEvent(new ClickEvent.RunCommand(command)));
    }

    public static void toast(String title, String text) {
        SystemToast.addOrUpdate(Minecraft.getInstance().getToastManager(), new SystemToast.SystemToastId(8000L),
                Component.literal(title), Component.literal(text));
    }

    private static void send(String target, String type, String address) {
        send(target, type, address, "");
    }

    private static void send(String target, String type, String address, String text) {
        JsonObject body = new JsonObject();
        body.addProperty("text", text);
        body.addProperty("target", target);
        body.addProperty("type", type);
        body.addProperty("address", address);
        Api.send("/send", body, r -> {
            System.out.println("[Nexo] yuborildi: " + type + " -> " + target + ", javob: " + r);
            if (r.has("error")) toast(L.t("Not sent", "Yuborilmadi"), target + ": " + r.get("error").getAsString());
            else if (type.equals("invite")) toast(L.t("Invite delivered", "Taklif serverga yetdi"), target);
        });
    }

    public static void askJoin(String nick, String text) {
        asked.put(nick, System.currentTimeMillis());
        send(nick, "join", "", text);
        toast(L.t("Request sent", "So'rov yuborildi"), nick);
    }

    /** Chatdagi tugma yoki taklif: dunyoni ochib, do'stga manzil yuboradi. */
    public static void open(String nick, String type) {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return;
        if (!server.isPublished()) {
            server.setUsesAuthentication(false); // cracked akkauntlar uchun
            if (!server.publishServer(null, false, HttpUtil.getAvailablePort())) {
                toast(L.t("Error", "Xato"), L.t("Could not open the world", "Dunyo ochilmadi"));
                return;
            }
            opened = server;
        }
        allowed.put(nick.toLowerCase(), System.currentTimeMillis() + (type.equals("accept") ? 40_000 : 120_000));
        String local = addresses(server.getPort());
        boolean tunnel = FabricLoader.getInstance().getAllMods().stream()
                .anyMatch(m -> m.getMetadata().getId().startsWith("e4"));
        if (!tunnel) {
            send(nick, type, local);
            return;
        }
        CompletableFuture.supplyAsync(() -> findCode()).whenComplete((found, error) -> mc.execute(() -> {
            if (error != null) System.out.println("[Nexo] tunnel xatosi: " + error);
            if (found == null) toast(L.t("No tunnel found", "Tunnel topilmadi"), L.t("Only local network will work", "Faqat lokal tarmoq ishlaydi"));
            send(nick, type, found == null ? local : local + "," + found);
        }));
    }

    /** e4all bergan taklif kodini 15 soniyagacha kutadi (reflection orqali). */
    private static String findCode() {
        for (int i = 0; i < 30; i++) {
            try {
                Object session = Class.forName("link.e4all.SessionManager").getMethod("current").invoke(null);
                if (session != null) {
                    Object code = session.getClass().getMethod("getShortInviteCode").invoke(session);
                    // qisqa kod biroz kechikishi mumkin, 5 soniyadan keyin uzun manzil olinadi
                    if (code == null && i >= 10) code = session.getClass().getField("assignedDomain").get(session);
                    if (code != null && !code.toString().isBlank()) return code.toString();
                }
                Thread.sleep(500);
            } catch (Throwable e) {
                System.out.println("[Nexo] e4all kodini olib bo'lmadi: " + e);
                break;
            }
        }
        return null;
    }

    public static void answer(String nick, boolean yes) {
        Long time = waiting.remove(nick);
        if (time == null || System.currentTimeMillis() - time > 30_000) {
            toast(L.t("Expired", "Eskirgan"), L.t("Request not found", "So'rov topilmadi"));
            return;
        }
        if (yes) open(nick, "accept");
        else send(nick, "deny", "");
    }

    private static String addresses(int port) {
        List<String> list = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a.getAddress().length == 4) list.add(a.getHostAddress() + ":" + port);
                }
            }
        } catch (Exception ignored) {
        }
        return String.join(",", list);
    }

    /** Manzillarni birma-bir tekshirib, ishlaganiga ulanadi. */
    public static void connect(String nick, String addresses) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            toast(L.t("Leave your world first", "Avval dunyodan chiqing"), L.t("Then try again", "Keyin qayta urinib ko'ring"));
            return;
        }
        invites.remove(nick);
        CompletableFuture.runAsync(() -> {
            for (String address : addresses.split(",")) {
                // "ip:port" bo'lsa avval tekshiramiz; e4all kodi bo'lsa to'g'ridan-to'g'ri ulanamiz
                if (address.matches("[0-9.]+:[0-9]+")) {
                    try (Socket socket = new Socket()) {
                        String[] p = address.split(":");
                        socket.connect(new InetSocketAddress(p[0], Integer.parseInt(p[1])), 1500);
                    } catch (Exception e) {
                        continue;
                    }
                }
                mc.execute(() -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                        new ServerData(nick, address, ServerData.Type.LAN), false, null));
                return;
            }
            mc.execute(() -> toast(L.t("Could not connect", "Ulanib bo'lmadi"), L.t("Check that you are on the same network", "Bitta tarmoqda ekaningizni tekshiring")));
        });
    }
}
