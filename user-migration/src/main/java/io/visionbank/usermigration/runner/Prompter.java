package io.visionbank.usermigration.runner;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;

/**
 * The one reader of the terminal's stdin, shared by everything that asks the user a question (a second reader
 * on System.in could swallow input the first one already buffered).
 */
@Component
public class Prompter {

    private final BufferedReader in = new BufferedReader(new InputStreamReader(System.in));

    /** Prints the prompt and returns the trimmed answer, or null when stdin is closed. */
    public String ask(String prompt) {
        System.out.print(prompt);
        System.out.flush();
        try {
            String line = in.readLine();
            return line == null ? null : line.trim();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
