Feature: First task in an existing Maven repository

  Scenario: An agent changes Java code and the change waits for review
    Given the environment is ready
    And the existing Maven repository "greeting"
    When the person starts task "work" in "greeting" on cli
    And the agent of "work" delivers the change "greet-by-name"
    Then the change of "work" waits at the gate
