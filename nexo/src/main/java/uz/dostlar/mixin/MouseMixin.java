package uz.dostlar.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uz.dostlar.Social;

/** Bildirishnoma ustidagi bosish ekrandagi tugmalarga yetib bormaydi. */
@Mixin(MouseHandler.class)
public class MouseMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void nexo$toastClick(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == 1 && info.button() == 0 && Social.toastClick()) ci.cancel();
    }
}
