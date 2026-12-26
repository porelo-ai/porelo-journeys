Feature: Install Porelo on a PC that already runs Claude Code

  Scenario: Porelo is ready and its vault holds the API key of Claude Code
    Given a PC on which Claude Code is signed in with "an API key" and Porelo is not installed
    When the person adds the package source on cli
    And the person installs "porelo*" on cli
    And the person sets up the account on cli
    And the person checks the PC on cli
    And the person takes the sign-in of "claude" into the vault on cli
    Then the environment is ready
