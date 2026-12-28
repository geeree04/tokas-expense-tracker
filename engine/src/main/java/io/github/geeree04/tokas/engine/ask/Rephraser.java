package io.github.geeree04.tokas.engine.ask;

import java.util.Optional;

/**
 * Says a question again in simple words. This is the only thing that an AI model does here: it is
 * given the question and nothing else, no amount and no entry, and it never answers.
 */
@FunctionalInterface
public interface Rephraser {

    /** For a device without an AI model of its own. */
    Rephraser NONE = question -> Optional.empty();

    /** Takes some seconds. Empty when there is no model, or when it has no idea either. */
    Optional<String> inSimpleWords(String question);
}
