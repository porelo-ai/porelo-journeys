package org.fuin.porelo.journeys;

/**
 * A comment of an agent that Porelo holds back until the person decides.
 *
 * @param id Its name at Porelo.
 * @param path The file it is about.
 * @param startLine First line it is about.
 * @param endLine Last line it is about.
 * @param text What it says.
 * @param edited Whether the person has changed the text.
 */
record HeldComment(String id, String path, int startLine, int endLine, String text, boolean edited) {

    /** What it says and where, such as {@code src/Tool.java:7: This is wrong}. */
    String shown() {
        return shown(path, endLine, text);
    }

    static String shown(String path, int line, String text) {
        return path + ":" + line + ": " + text;
    }
}
