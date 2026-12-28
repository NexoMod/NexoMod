package uz.dostlar.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import uz.dostlar.Social;

/** Bildirishnoma ustida turganda ekran sichqonchani "ko'rmaydi". */
@Mixin(Screen.class)
public class ScreenHoverMixin {
    @ModifyVariable(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int nexo$mouseX(int mouseX) {
        return Social.toastHover() ? -1 : mouseX;
    }

    @ModifyVariable(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int nexo$mouseY(int mouseY) {
        return Social.toastHover() ? -1 : mouseY;
    }
}
