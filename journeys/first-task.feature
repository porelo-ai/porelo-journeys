Feature: First task in an existing Maven repository

  Scenario: An agent changes Java code and the change waits for review
    Given the environment is ready
    And the existing Maven repository "utils4j"
    When the person starts task "work" in "utils4j" on cli with the request "Add a method abbreviate to Utils4J that shortens a text to a maximum length and ends it with three dots. Add tests, run them, then commit and push." and accepts the proposed setup
    Then the change of "work" waits at the gate
