package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.surface.intellij.Ide;
import org.fuin.provewalk.surface.intellij.Viewer;

/** The person's IDE with Porelo's plugin. */
interface IdeProgram {

    /** What is not installed but needed. */
    List<String> missing();

    /** Starts it with a project for somebody who watches. The caller ends it. */
    Ide start(Path project, Timeline timeline, Viewer viewer) throws Exception;
}
