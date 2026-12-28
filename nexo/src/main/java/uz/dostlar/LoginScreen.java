package uz.dostlar;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Premium o'zi kiradi. Cracked: Gmail kodi va parol bilan. */
public class LoginScreen extends BaseScreen {
    private EditBox email, code, first, second;
    private boolean checked, registered, busy;

    public LoginScreen(Screen parent) {
        super(L.t("Nexo: sign in", "Nexo: kirish"), parent);
        status = L.t("Checking...", "Tekshirilmoqda...");
    }

    @Override
    protected void build() {
        int x = width / 2 - 100;
        text("Nickname: " + minecraft.getUser().getName(), x, 30);
        if (checked && registered) {
            first = secret(first, L.t("Password", "Parol"), x, 46);
            button(L.t("Sign in", "Kirish"), x, 72, 200, this::submit);
        } else if (checked) {
            email = input(email, L.t("Gmail address", "Gmail manzil"), x, 42, 200, 64);
            button(L.t("Send code", "Kod yuborish"), x, 65, 200, this::sendCode);
            code = input(code, L.t("6-digit code", "6 xonali kod"), x, 92, 200, 6);
            first = secret(first, L.t("Password (min. 6 chars)", "Parol (kamida 6 belgi)"), x, 115);
            second = secret(second, L.t("Repeat password", "Parolni takrorlang"), x, 138);
            button(L.t("Create account", "Akkaunt yaratish"), x, 165, 200, this::submit);
        }
        button(L.t("Back", "Orqaga"), x, height - 26, 200, this::onClose);
        if (!checked && !busy) {
            busy = true;
            Api.send("/auth/status", null, r -> {
                busy = false;
                if (r.has("error")) {
                    status = L.t("Could not reach the server", "Serverga ulanib bo'lmadi");
                    return;
                }
                checked = true;
                registered = r.get("registered").getAsBoolean();
                status = "";
                if (r.get("premium").getAsBoolean()) {
                    checked = false;
                    busy = true;
                    status = L.t("Checking...", "Tekshirilmoqda...");
                    Social.premiumLogin(ok -> {
                        if (ok) minecraft.setScreen(new FriendsScreen(parent));
                        else status = L.t("This nick belongs to a premium player. Choose another.", "Bu nick premium egasiniki. Boshqa nick tanlang.");
                    });
                }
                refreshView();
            });
        }
    }

    private EditBox secret(EditBox old, String hint, int x, int y) {
        EditBox box = input(old, hint, x, y, 200, 64);
        box.addFormatter((s, i) -> FormattedCharSequence.forward("*".repeat(s.length()), Style.EMPTY));
        return box;
    }

    private void sendCode() {
        JsonObject body = new JsonObject();
        body.addProperty("email", email.getValue().trim());
        status = L.t("Sending code...", "Kod yuborilmoqda...");
        Api.send("/auth/code", body, r -> status = r.has("error")
                ? message(r) : L.t("Code sent. Check your spam folder too.", "Kod yuborildi. Spam papkasini ham qarang."));
    }

    private void submit() {
        if (!registered && !first.getValue().equals(second.getValue())) {
            status = L.t("Passwords do not match", "Parollar bir xil emas");
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("password", first.getValue());
        if (!registered) {
            body.addProperty("email", email.getValue().trim());
            body.addProperty("code", code.getValue().trim());
        }
        Api.send(registered ? "/auth/login" : "/auth/register", body, this::finish);
    }

    private static String message(JsonObject r) {
        return switch (r.get("error").getAsString()) {
            case "wrong_password" -> L.t("Wrong password", "Parol noto'g'ri");
            case "short_password" -> L.t("Password must be at least 6 characters", "Parol kamida 6 belgi bo'lsin");
            case "premium_nick", "not_premium" -> L.t("This is a premium nick, you cannot use it", "Bu nick premium, uni ishlatib bo'lmaydi");
            case "nick_taken" -> L.t("This nick is taken", "Bu nick band");
            case "bad_email" -> L.t("Enter a valid Gmail address", "Gmail manzilini to'g'ri yozing");
            case "email_taken" -> L.t("This Gmail already has an account", "Bu Gmail bilan akkaunt bor");
            case "bad_code" -> L.t("Code is wrong or expired", "Kod noto'g'ri yoki eskirgan");
            case "mail_failed" -> L.t("Code was not sent", "Kod yuborilmadi");
            case "wait" -> L.t("Wait a moment and try again", "Biroz kutib, qayta urinib ko'ring");
            default -> L.t("Error", "Xatolik");
        };
    }

    private void finish(JsonObject r) {
        if (r.has("token")) {
            Api.setToken(r.get("token").getAsString());
            Social.poll();
            minecraft.setScreen(new FriendsScreen(parent));
        } else {
            status = r.has("error") ? message(r) : L.t("Error", "Xatolik");
        }
    }
}
