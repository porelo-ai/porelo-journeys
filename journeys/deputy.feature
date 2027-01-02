Feature: The deputy of a plan

  Scenario: The deputy reports a stalled task, and the planner stops it and asks the person
    Given the environment is ready
    And the stories "Greet politely" and "Say goodbye politely" of the project "deputy-journey" are not planned yet
    When the person opens the window of Porelo on window
    And the person makes a plan of the stories "Greet politely" and "Say goodbye politely" on window
    And the person lets an agent analyze the plan on window
    And the person accepts the analysis on window
    And the person releases the plan with a deputy on window
    Then the planner stops the task for "Say Good night" on the report of the deputy
    And the work on "Greet with Good day" is done and was never stopped
    When the person sees on window that "Say Good night" asks them, since its task was stopped on a report of the deputy
    And the person reads in the plan's report on window why the task for "Say Good night" was stopped
