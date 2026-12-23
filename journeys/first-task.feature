Feature: First task in an existing Maven repository

  Scenario: An agent changes Java code and the change waits for review
    Given the environment is ready
    And the existing Maven repository "greeting"
    When the person starts task "work" in "greeting" on cli with the request "Let Greeting greet a person by name. Adapt the class and its test, then commit and push."
    Then the change of "work" waits at the gate
