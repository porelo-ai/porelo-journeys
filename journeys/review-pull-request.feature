Feature: Have a pull request reviewed

  Scenario: An agent reviews the pull request of a colleague, and the person decides what reaches the pull request
    Given the environment is ready
    And the pull request "Add discount and average" of a colleague in the repository "invoices"
    When the person opens the window of Porelo on window
    And the person begins a new task on this computer in the project "Default" on window
    And the person chooses the checkout "invoices" on window
    And the person chooses the pull request "Add discount and average" of "invoices" on window
    And the person lets the agent of "review-1" review the pull request in "invoices" on window and asks "Also fix the faults in the code."
    And the person opens "invoices" on ide
    And the person reads the waiting comments of "review-1" on ide
    And the person rewords the comment about the "discount" of "review-1" as "With 10 percent off, 1000 becomes 1100 instead of 900." on ide
    And the person releases the reworded comment of "review-1" on ide
    And the person refuses another comment of "review-1" on ide
    And the person looks at the released comment of "review-1" at the pull request on browser
    And the person opens the review of "review-1" on ide
    And the person approves "review-1" on ide
    And the person looks at the branch of "review-1" on ide
    And the person merges the repair of "review-1" into the branch of the pull request on ide
    And the person pushes the repair of "review-1" to the pull request on ide
    And the person looks at the comment and the repair of "review-1" at the pull request on browser
    And the person looks at the changed lines of the repair of "review-1" on browser
    Then only the released comment and the repair of "review-1" are at the pull request in "invoices"
