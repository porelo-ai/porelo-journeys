package org.fuin.porelo.journeys;

import java.util.List;

/**
 * How Porelo comes onto the PC.
 *
 * @param source Lines that add the package source, as Porelo's own guide gives them.
 * @param install Start of the line that installs packages; their names follow.
 * @param query Start of the command that lists packages with their state; a pattern follows.
 */
record Installer(List<String> source, String install, List<String> query) {

    private static final String REPOSITORY = "https://fuinorg.jfrog.io/artifactory/";

    /** Installs from the snapshots, because the releases do not have the adapter for Maven yet. */
    static final Installer APT = new Installer(List.of(
            "curl -fsSL " + REPOSITORY + "api/security/keypair/porelo-packages/public -o /tmp/porelo.asc",
            "gpg --show-keys --with-colons /tmp/porelo.asc"
                    + " | grep -q '^fpr:::::::::BF27A2FA637F505CAFBE431768D19D175D904415:'"
                    + " && sudo gpg --dearmor -o /usr/share/keyrings/porelo.gpg < /tmp/porelo.asc",
            "echo \"deb [signed-by=/usr/share/keyrings/porelo.gpg] " + REPOSITORY
                    + "porelo-dist-deb snapshots main\" | sudo tee /etc/apt/sources.list.d/porelo.list",
            "sudo apt update"),
            "sudo apt install", List.of("dpkg-query", "--show", "--showformat", "${Package} ${db:Status-Status}\\n"));

    /** Copies the lists. */
    Installer {
        source = List.copyOf(source);
        query = List.copyOf(query);
    }
}
