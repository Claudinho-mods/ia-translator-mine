package dev.aitranslator;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.Map;

/**
 * Envolve o Language do jogo. Se a chave tem tradução por IA e o idioma do jogo ainda mostra
 * o texto em inglês, devolve a tradução. Se outra fonte (resource pack) já traduziu, respeita-a.
 */
final class AiLanguage extends Language {
    private final Language delegate;
    private final Map<String, TranslationManager.Entry> store;

    AiLanguage(Language delegate, Map<String, TranslationManager.Entry> store) {
        this.delegate = delegate;
        this.store = store;
    }

    @Override
    public String getOrDefault(String key, String defaultValue) {
        TranslationManager.Entry e = store.get(key);
        if (e != null) {
            if (delegate.has(key)) {
                String current = delegate.getOrDefault(key);
                if (!current.equals(e.en)) return current; // já traduzido por outro pack
            }
            return e.tr;
        }
        return delegate.getOrDefault(key, defaultValue);
    }

    @Override
    public boolean has(String key) {
        return store.containsKey(key) || delegate.has(key);
    }

    @Override
    public boolean isDefaultRightToLeft() {
        return delegate.isDefaultRightToLeft();
    }

    @Override
    public FormattedCharSequence getVisualOrder(FormattedText text) {
        return delegate.getVisualOrder(text);
    }
}
