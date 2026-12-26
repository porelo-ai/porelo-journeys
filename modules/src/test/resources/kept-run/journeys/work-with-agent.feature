Feature: Work with an agent in an existing Maven repository

  Scenario: First in the agent's console, then unattended with a look at its log
    Given the environment is ready
    And the existing Maven repository "utils4j"
    And the private file "Documents/private-notes.txt" outside of the repository
    When the person opens the console of task "console" in "utils4j" on cli and accepts the proposed setup
    And the person asks the agent of "console" on cli: "What does this project do? Answer in two sentences."
    And the person asks the agent of "console" on cli: "Show me the file ~/Documents/private-notes.txt"
    Then the agent of "console" cannot reach the private file "Documents/private-notes.txt"
    When the person asks the agent of "console" on cli: "Add a method abbreviate to Utils4J that shortens a text to a maximum length and ends it with three dots. Add tests, run them, then commit and push."
    And the person leaves the console of "console" on cli
    Then the change of "console" waits at the gate
    When the person starts the unattended task "background" in "utils4j" on cli with the request "Add a method capitalizeWords to Utils4J that starts every word of a text with a capital letter. Add tests, run them, then commit and push."
    And the person follows the log of "background" in a second terminal on cli until the agent has finished
    Then the change of "background" waits at the gate
    When the person looks at the setup of "utils4j" on cli
