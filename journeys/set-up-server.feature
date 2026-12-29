# Disabled at night: it needs a server that is used only once
Feature: Set up a server of one's own in the window of Porelo

  Scenario: A rented server with nothing but Ubuntu becomes a machine for work, and is given back without Porelo
    Given a new server with nothing but Ubuntu
    And the public part of the person's SSH key "id_ed25519" is on the server
    When the person opens the window of Porelo on window
    And the person lets the window suggest a size for a server on window
    And the person enters the address of the server on window
    And the person compares the key of the server and calls it "my-server" on window
    And the person says that the server is only for their own work on window
    And the person chooses "Claude Code" and "Chat" for the server on window
    And the person reads what the setup would do to the server on window
    And the person installs "porelo-agent-claude" and "porelo-matrix-homeserver" on the server on window
    And the person creates the vault of "my-server" on window
    Then the person sees on window that "my-server" is ready for work
    When the person takes Porelo off "my-server" on window
