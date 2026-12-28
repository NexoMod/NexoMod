package uz.dostlar.mixin;

import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** e4all ning "World hosted", taklif kodi va salomlashuv xabarlarini chatdan yashiradi. Xatolar ko'rinaveradi. */
@Pseudo
@Mixin(targets = "link.e4all.Mirror", remap = false)
public class E4allChatMixin {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void nexo$hide(Component message, CallbackInfo ci) {
        String s = message.getString();
        if (s.contains("World hosted") || s.contains("Invite Code") || s.contains("hosted on domain")
                || s.contains("Thanks for using e4all")) ci.cancel();
    }
}
