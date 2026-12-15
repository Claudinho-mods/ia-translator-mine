package br.com.aiitemtranslator.mixin;

import br.com.aiitemtranslator.TranslationManager;
import net.minecraft.locale.Language;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Language.class)
public abstract class LanguageMixin {
    @Inject(method = "getOrDefault(Ljava/lang/String;)Ljava/lang/String;", at = @At("RETURN"), cancellable = true)
    private void aiItemTranslator$translateMissingModText(String key, CallbackInfoReturnable<String> cir) {
        String original = cir.getReturnValue();
        if (original == null) {
            return;
        }

        // The manager checks the actual locale's translation files and preserves
        // any real translation before deciding whether to use the AI fallback.
        String fallback = TranslationManager.onMissingTranslationKey(key, original);
        if (fallback != null && !fallback.isBlank()) {
            cir.setReturnValue(fallback);
        }
    }
}
