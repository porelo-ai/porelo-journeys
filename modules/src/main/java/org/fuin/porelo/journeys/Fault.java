package org.fuin.porelo.journeys;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** The mistakes in the pull request that an agent has to find. */
enum Fault {

    /** The discount is added to the price. */
    DISCOUNT("discount", "static int discounted(", "returnprice\\+price\\*percent"),

    /** The loop runs one step too far. */
    AVERAGE("average", "static int average(", "i<=prices\\.length(?!-1)");

    /** The changed file. */
    static final String FILE = "src/Invoice.java";

    static final String BRANCH = "discount-and-average";

    /** What an IDE writes into the checkout is no part of the project. */
    static final String IGNORED = """
            .idea/
            *.iml
            """;

    static final String README = """
            # Invoices

            Calculates invoices. All prices are in cents.
            """;

    static final String CODE = """
            /** Calculates with prices in cents. */
            final class Invoice {

                private Invoice() {
                }

                /** Takes the discount in percent off the price. */
                static int discounted(int price, int percent) {
                    return price + price * percent / 100;
                }

                /** Returns the average of the prices. */
                static int average(int[] prices) {
                    int sum = 0;
                    for (int i = 0; i <= prices.length; i++) {
                        sum += prices[i];
                    }
                    return sum / prices.length;
                }
            }
            """;

    private final String word;

    private final String method;

    /** Finds the mistake in code without spaces and parentheses, which a repair can move without repairing anything. */
    private final Pattern wrong;

    Fault(String word, String method, String wrong) {
        this.wrong = Pattern.compile(wrong);
        this.word = word;
        this.method = method;
    }

    /** The mistake that a journey names with one word. */
    static Fault named(String word) {
        return Stream.of(values()).filter(fault -> fault.word.equals(word)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The pull request has no mistake \"" + word + "\""));
    }

    /** The mistakes about which no comment says anything. */
    static List<Fault> withoutComment(List<HeldComment> comments) {
        return Stream.of(values()).filter(fault -> comments.stream().noneMatch(fault::isAt)).toList();
    }

    /** The mistakes that some code still has. The code is only read, because an agent has written it. */
    static List<Fault> in(String code) {
        final String bare = code.replaceAll("[\\s()]", "");
        return Stream.of(values()).filter(fault -> fault.wrong.matcher(bare).find()).toList();
    }

    /** Whether a comment stands at the method with this mistake or its description. An agent chooses the lines itself. */
    boolean isAt(HeldComment comment) {
        final List<String> lines = CODE.lines().toList();
        int first = 0;
        while (!lines.get(first).contains(method)) {
            first++;
        }
        int last = first;
        while (!lines.get(last).equals("    }")) {
            last++;
        }
        // Lines count from 1, so this is the line of the description above the method.
        return comment.path().equals(FILE) && comment.startLine() <= last + 1 && comment.endLine() >= first;
    }
}
