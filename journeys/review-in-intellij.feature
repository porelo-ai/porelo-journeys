Feature: Review the agent's Java code in IntelliJ

  Scenario: The person reads the change and approves it in the IDE
    Given the change of "console" waits at the gate
    When the person opens "utils4j" on ide
    And the person opens the review of "console" on ide
    And the person approves "console" on ide
    And the person looks at the branch of "console" on ide
    Then the change of "console" is on its own branch in "utils4j"
