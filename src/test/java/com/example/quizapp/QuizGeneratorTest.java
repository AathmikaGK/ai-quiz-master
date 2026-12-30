package com.example.quizapp;

import com.example.quizapp.Models.Question;
import com.example.quizapp.Models.QuizGenerator;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class QuizGeneratorTest {

    private static String item(String text) {
        return item(text, "a", "b", "c", "d");
    }

    private static String item(String text, String correct, String wrong1, String wrong2, String wrong3) {
        return String.format("{\"question\":\"%s\",\"correctAnswer\":\"%s\",\"incorrectAnswer1\":\"%s\","
                + "\"incorrectAnswer2\":\"%s\",\"incorrectAnswer3\":\"%s\"}", text, correct, wrong1, wrong2, wrong3);
    }

    private static String quiz(String... items) {
        return "{\"Quiz\":[" + String.join(",", items) + "]}";
    }

    /** A model that gives the listed replies in order and records the prompts. */
    private static QuizGenerator generator(List<String> prompts, String... replies) {
        Deque<String> queue = new ArrayDeque<>(List.of(replies));
        QuizGenerator.Model model = prompt -> {
            prompts.add(prompt);
            return queue.remove();
        };
        return new QuizGenerator(model, model);
    }

    @Test
    public void parsesQuestionFields() {
        Question question = QuizGenerator.parseQuestions(quiz(item("Q1", "w", "x", "y", "z"))).get(0);
        assertEquals("Q1", question.getQuestionText());
        assertEquals("w", question.getCorrectAnswer());
        assertEquals("x", question.getIncorrectAnswer1());
        assertEquals("y", question.getIncorrectAnswer2());
        assertEquals("z", question.getIncorrectAnswer3());
    }

    @Test
    public void acceptsLowerCaseKeyNumbersAndSingleObject() {
        String numbers = "{\"quiz\":[{\"question\":\"2+2?\",\"correctAnswer\":4,\"incorrectAnswer1\":3,"
                + "\"incorrectAnswer2\":5,\"incorrectAnswer3\":6}]}";
        assertEquals("4", QuizGenerator.parseQuestions(numbers).get(0).getCorrectAnswer());
        assertEquals(1, QuizGenerator.parseQuestions(item("Q1")).size());
    }

    @Test
    public void rejectsRepliesThatAreNotAQuiz() {
        String complete = quiz(item("Q1"));
        String missingBrace = complete.substring(0, complete.length() - 1);
        for (String reply : new String[]{null, "", "Sure! Here is your quiz.", missingBrace, "{\"answers\":[]}"}) {
            assertThrows(IllegalArgumentException.class, () -> QuizGenerator.parseQuestions(reply), reply);
        }
    }

    @Test
    public void skipsIncompleteQuestions() {
        String reply = quiz(
                "{\"question\":\"no answers\"}",
                item(""),
                item("placeholder", "...", "b", "c", "d"),
                item("repeated option", "Paris", "paris ", "c", "d"),
                "\"not an object\"",
                item("good"));
        List<Question> questions = QuizGenerator.parseQuestions(reply);
        assertEquals(1, questions.size());
        assertEquals("good", questions.get(0).getQuestionText());
    }

    @Test
    public void retriesAfterInvalidReply() throws Exception {
        List<String> prompts = new ArrayList<>();
        List<Question> questions = generator(prompts, "{broken", quiz(item("Q1"), item("Q2")))
                .generateQuestions(n -> "want " + n, 2);
        assertEquals(2, questions.size());
        assertEquals(List.of("want 2", "want 2"), prompts);
    }

    @Test
    public void asksForMissingQuestionsAndIgnoresRepeats() throws Exception {
        List<String> prompts = new ArrayList<>();
        String[] first = new String[14];
        for (int i = 0; i < first.length; i++) {
            first[i] = item("Q" + i);
        }
        List<Question> questions = generator(prompts, quiz(first),
                quiz(item("q0"), item("N1")), quiz(item("N2"), item("N3"), item("N4"), item("N5"), item("N6")))
                .generateQuestions(n -> "want " + n, 20);
        assertEquals(20, questions.size());
        assertEquals(20, questions.stream().map(Question::getQuestionText).distinct().count());
        assertEquals(List.of("want 20", "want 6", "want 5"), prompts);
    }

    @Test
    public void dropsExtraQuestions() throws Exception {
        List<Question> questions = generator(new ArrayList<>(), quiz(item("Q1"), item("Q2"), item("Q3")))
                .generateQuestions(n -> "", 2);
        assertEquals(2, questions.size());
    }

    @Test
    public void givesUpAfterFiveAttempts() {
        List<String> prompts = new ArrayList<>();
        QuizGenerator generator = generator(prompts, "x", "x", "x", "x", "x", "x");
        assertThrows(IllegalStateException.class, () -> generator.generateQuestions(n -> "", 1));
        assertEquals(5, prompts.size());
    }

    @Test
    public void doesNotRetryWhenModelIsUnreachable() {
        List<String> prompts = new ArrayList<>();
        QuizGenerator.Model model = prompt -> {
            prompts.add(prompt);
            throw new IOException("connection refused");
        };
        QuizGenerator generator = new QuizGenerator(model, model);
        assertThrows(IOException.class, () -> generator.generateQuestions(n -> "", 1));
        assertEquals(1, prompts.size());
    }

    @Test
    public void generatesWholeQuiz() throws Exception {
        List<String> prompts = new ArrayList<>();
        QuizGenerator.GeneratedQuiz generated = generator(prompts,
                quiz(item("Q1"), item("Q2")), "\"Halves\"", "{\"timerSeconds\":60}")
                .generateQuiz(2, "fractions", "Year 5", "Australia", "Mathematics", "Easy");
        assertEquals("Halves", generated.title());
        assertEquals(60, generated.timerSeconds());
        assertEquals(2, generated.questions().size());
        assertTrue(prompts.get(0).contains("topic of fractions"));
        assertTrue(prompts.get(2).contains("Q1\nQ2"));
    }

    @Test
    public void readsTimerOrFallsBack() {
        assertEquals(120, QuizGenerator.parseTimer("{\"Quiz\":[{\"timerSeconds\":\"120\"}]}", 5));
        assertEquals(90, QuizGenerator.parseTimer("{\"timerSeconds\":90}", 5));
        assertEquals(150, QuizGenerator.parseTimer("{\"Quiz\":[{\"timerSeconds\":5}]}", 5));
        assertEquals(150, QuizGenerator.parseTimer("{\"Quiz\":[]}", 5));
        assertEquals(150, QuizGenerator.parseTimer("not json", 5));
    }

    @Test
    public void readsTitle() {
        assertEquals("Fractions", QuizGenerator.parseTitle("\"Fractions\"", "topic"));
        assertEquals("Fractions", QuizGenerator.parseTitle("Here is a title: \"Fractions\"", "topic"));
        assertEquals("Fractions", QuizGenerator.parseTitle("Fractions\nmore text", "topic"));
        assertEquals("topic", QuizGenerator.parseTitle("  ", "topic"));
    }
}
