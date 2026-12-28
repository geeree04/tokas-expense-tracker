package io.github.geeree04.tokas.engine.guess;

import io.github.geeree04.tokas.engine.Category;
import java.util.Optional;

/** Something that has learned from examples what words are about. */
@FunctionalInterface
public interface CategoryModel {

    /** Knows nothing. */
    CategoryModel NONE = text -> Optional.empty();

    /** Empty when it is not sure. */
    Optional<Category> guess(String text);
}
