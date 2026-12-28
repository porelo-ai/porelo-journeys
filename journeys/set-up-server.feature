# Disabled at night: it needs a server that is used only once
Feature: Set up a server of one's own in the window of Porelo

  Scenario: A rented server with nothing but Ubuntu becomes a machine for work
    Given a new server with nothing but Ubuntu
    And the public part of the person's SSH key "id_ed25519" is on the server
    When the person opens the window of Porelo on window
    And the person adds the new machine "my-server" on window
    And the person identifies themselves with their SSH key on window
    And the person enters the address of the server and compares its key on window
    And the person chooses "porelo-agent-claude" and "porelo-matrix-homeserver" for the server on window
    And the person reads what the setup would do to the server on window
    And the person installs "porelo-agent-claude" and "porelo-matrix-homeserver" on the server on window
    And the person connects to "my-server" on window
    And the person creates the vault of "my-server" on window
    And the person closes the way in for root and passwords on window
    Then the person sees on window that "my-server" is ready for work
