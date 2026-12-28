package io.github.geeree04.tokas.engine.receipt;

/**
 * A piece of text on a photo, as the text reader of the phone gives it.
 *
 * @param x the middle, from the left
 * @param y the middle, from the top
 * @param angle how far the text is turned clockwise, in degrees
 */
public record TextLine(String text, double x, double y, double height, double angle) {}
