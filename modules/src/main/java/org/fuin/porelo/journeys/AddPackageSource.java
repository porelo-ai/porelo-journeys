package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person tells the PC where Porelo's packages come from, and checks the key that signs them. */
@Step(value = "the person adds the package source on {surface}", surface = InstallationSurface.class)
final class AddPackageSource implements Module {

    private final Workstation workstation;

    AddPackageSource(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("there is no package source for Porelo", () -> !workstation.hasPackageSource());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(InstallationSurface.class).addPackageSource();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.lasting("there is a package source for Porelo", workstation::hasPackageSource);
    }
}
