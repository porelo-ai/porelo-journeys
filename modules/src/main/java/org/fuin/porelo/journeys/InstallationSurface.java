package org.fuin.porelo.journeys;

import java.nio.file.Path;

/** Ways in which a person brings Porelo onto their PC. */
public interface InstallationSurface {

    /** Tells the PC where Porelo's packages come from. */
    void addPackageSource() throws Exception;

    /** Installs all packages that match the pattern. */
    void install(String packages) throws Exception;

    /**
     * Prepares the account and creates its vault.
     *
     * @param passphrase File with the passphrase that the person chooses for the vault.
     */
    void setUp(Path passphrase) throws Exception;

    /** Lets Porelo check whether this PC can run tasks. */
    void check() throws Exception;

    /** Copies the API key that an agent already has on this PC into the vault. A subscription is not taken over. */
    void takeSignInOver(String agent) throws Exception;
}
