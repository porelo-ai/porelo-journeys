# Disabled at night: it needs an SSH key and a token for GitHub
Feature: Start a task with several repositories in the window of Porelo

  Scenario: The person starts in the window and goes on in the console
    When the person opens the window of Porelo on window
    And the person begins a new task on this computer in the project "Default" on window
    And the person chooses the repositories "utils4j", "units4j" and "objects4j" on window
    And the person names the new checkout "fuin-libs" on window
    And the person chooses the agent and starts the task "fuin-libs" on window
    Then the task "fuin-libs" runs
    When the person lists the tasks on cli
    And the person looks at the subtrees of "fuin-libs" on cli
    And the person asks the agent of "fuin-libs" on cli: "Add a short section 'Related libraries' to the README of utils4j, units4j and objects4j that explains how the three belong together. Then commit and push."
    And the person leaves the console of "fuin-libs" on cli
    And the person looks at the tasks of this computer on window
    And the person looks at their machines on window
    Then the person sees on window that the change of "fuin-libs" waits at the gate
