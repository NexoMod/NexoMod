package uz.dostlar;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class DostlarClient implements ClientModInitializer {
    private int ticks;

    private static LiteralArgumentBuilder<CommandSourceStack> reply(String word, boolean yes) {
        return Commands.literal(word).then(Commands.argument("nick", StringArgumentType.word()).executes(ctx -> {
            var player = ctx.getSource().getPlayer();
            Minecraft mc = Minecraft.getInstance();
            // faqat dunyo egasi javob bera oladi
            if (player == null || !player.getGameProfile().name().equalsIgnoreCase(mc.getUser().getName())) return 0;
            String nick = StringArgumentType.getString(ctx, "nick");
            mc.execute(() -> Social.answer(nick, yes));
            return 1;
        }));
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("nexo", "main"));
        KeyMapping open = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.nexo.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, category));

        KeyMapping yes = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.nexo.accept", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, category));
        KeyMapping no = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.nexo.deny", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, category));

        // Bosh menyuga kvadrat tugma: o'ngdagi oxirgi tugmadan keyin
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof TitleScreen)) return;
            var widgets = Screens.getWidgets(screen);
            int y = height / 4 + 48 + 84;
            for (var w : widgets) {
                if (w.getMessage().equals(Component.translatable("menu.quit"))) y = w.getY();
            }
            int x = width / 2 + 128; // boshqa modning tugmasi shu joygacha yetadi
            for (var w : widgets) {
                if (w.getY() == y && w.getWidth() <= 200) x = Math.max(x, w.getX() + w.getWidth() + 4);
            }
            SpriteIconButton button = SpriteIconButton.builder(Component.literal(L.t("Friends", "Do'stlar")),
                            b -> Social.openMenu(screen), true)
                    .size(20, 20)
                    .sprite(Identifier.fromNamespaceAndPath("nexo", "icon/friends"), 16, 16)
                    .build();
            button.setPosition(x, y);
            widgets.add(button);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
                Commands.literal("nexo")
                        .then(reply("qabul", true))
                        .then(reply("rad", false))));

        // Mod ochgan dunyoga faqat ruxsat berilgan do'stlar kiradi
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (server != Social.opened) return;
            // ega dunyo ochilishidan oldin kirgan, shuning uchun bu yerda hech kim istisno emas
            String name = handler.player.getGameProfile().name();
            Long until = Social.allowed.remove(name.toLowerCase());
            if (until == null || until < System.currentTimeMillis()) {
                handler.disconnect(Component.literal(L.t("The world owner has not allowed you", "Dunyo egasi ruxsat bermagan")));
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (ticks % 40 == 20) Social.autoLogin();
            if (ticks++ % 100 == 0) Social.poll();
            // do'st belgisi: boshi ustida yurakcha (faqat senga ko'rinadi)
            if (ticks % 20 == 0 && client.level != null) {
                for (var p : client.level.players()) {
                    if (p != client.player && !p.isInvisible() && Social.isFriend(p.getGameProfile().name())) {
                        client.level.addParticle(ParticleTypes.HEART, p.getX(), p.getY() + 2.4, p.getZ(), 0, 0, 0);
                    }
                }
            }
            while (open.consumeClick()) Social.openMenu(null);
            while (yes.consumeClick()) if (Social.current != null) Social.current.answer(true);
            while (no.consumeClick()) if (Social.current != null) Social.current.answer(false);
            Social.showPending(client);
        });
    }
}
