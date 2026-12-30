package com.example.quizapp.Models;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Turns language model replies into quiz data. Replies are checked before use,
 * and the model is asked again when a reply is unusable or short of questions.
 */
public class QuizGenerator {

    /** Sends a prompt to a language model and returns its reply. */
    @FunctionalInterface
    public interface Model {
        String reply(String prompt) throws Exception;
    }

    static final int MAX_ATTEMPTS = 5;
    private static final int MIN_REQUEST = 5;
    private static final int MIN_SECONDS_PER_QUESTION = 10;
    private static final int DEFAULT_SECONDS_PER_QUESTION = 30;
    private static final int MAX_SECONDS_PER_QUESTION = 180;
    private static final Pattern QUOTED = Pattern.compile("[\"“]([^\"“”]+)[\"”]");

    private final Model jsonModel;
    private final Model textModel;

    /** A generated quiz that has not been saved yet. */
    public record GeneratedQuiz(String title, int timerSeconds, List<Question> questions) {}

    /**
     * @param jsonModel a language model set to reply in JSON, used for questions and the timer
     * @param textModel a language model replying in plain text, used for the title
     */
    public QuizGenerator(Model jsonModel, Model textModel) {
        this.jsonModel = jsonModel;
        this.textModel = textModel;
    }

    /**
     * Generates the questions, title and timer for a quiz from the user's choices.
     * @throws IllegalStateException if the model does not supply enough questions
     * @throws Exception if the model cannot be reached
     */
    public GeneratedQuiz generateQuiz(int count, String topic, String yearLevel, String country,
                                      String subject, String difficulty) throws Exception {
        List<Question> questions = generateQuestions(
                n -> questionPrompt(n, topic, yearLevel, country, subject, difficulty), count);
        String questionList = questions.stream()
                .map(Question::getQuestionText)
                .collect(Collectors.joining("\n"));

        String title = parseTitle(textModel.reply(titlePrompt(questionList)), topic);
        int timer = parseTimer(jsonModel.reply(timerPrompt(yearLevel, questionList)), questions.size());
        return new GeneratedQuiz(title, timer, questions);
    }

    private static String questionPrompt(int count, String topic, String yearLevel, String country,
                                         String subject, String difficulty) {
        return String.format("""
                You are a helpful assistant. Please output the following data as JSON:
                {
                  "Quiz": [
                    {
                      "question": "...",
                      "correctAnswer": "...",
                      "incorrectAnswer1": "...",
                      "incorrectAnswer2": "...",
                      "incorrectAnswer3": "..."
                    }
                  ]
                }

                Populate the 'Quiz' array with %d entries for %d questions on the topic of %s, subject of %s %s %s, %s difficulty .
                Use realistic data for:
                - question
                - correctAnswer
                - incorrectAnswer1
                - incorrectAnswer2
                - incorrectAnswer3

                The four answers to each question must all be different from each other.
                Only return valid JSON without additional commentary.
                """, count, count, topic, yearLevel, country, subject, difficulty);
    }

    private static String titlePrompt(String questionList) {
        return String.format("""
                Generate a single title that summarises the topic of this quiz:
                %s
                The response is just one title in quotations like such: "title"
                """, questionList);
    }

    private static String timerPrompt(String yearLevel, String questionList) {
        return String.format("""
                You are a helpful assistant. Please output the following data as JSON:
                {
                  "Quiz": [
                    {
                      "timerSeconds": "..."
                    }
                  ]
                }

                Populate the 'Quiz' array with a timer in seconds, the time should be a number with no unit provided. The time is based upon these quiz questions for a %s Australian student:
                %s

                Use realistic data for:
                - timerSeconds

                Only return valid JSON without additional commentary.
                """, yearLevel, questionList);
    }

    /**
     * Asks the model for questions until enough valid, unique ones have been collected.
     * A retry asks for the number still missing, but never fewer than five (or the whole quiz if
     * smaller), and repeats are dropped here. Listing the existing questions in the prompt is
     * avoided on purpose: llama3.2 tends to copy the list back instead of writing new ones.
     * @param promptFor builds the prompt for a given number of questions
     * @param count the number of questions wanted
     * @return exactly {@code count} questions, not yet attached to a quiz
     * @throws IllegalStateException if the model does not supply enough questions
     * @throws Exception if the model cannot be reached
     */
    public List<Question> generateQuestions(IntFunction<String> promptFor, int count) throws Exception {
        Map<String, Question> questions = new LinkedHashMap<>();
        String lastProblem = "";

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            int request = Math.max(count - questions.size(), Math.min(count, MIN_REQUEST));
            String prompt = promptFor.apply(request);

            try {
                for (Question question : parseQuestions(jsonModel.reply(prompt))) {
                    questions.putIfAbsent(normalise(question.getQuestionText()), question);
                }
                lastProblem = "only " + questions.size() + " of " + count + " questions were usable";
            } catch (IllegalArgumentException e) {
                lastProblem = e.getMessage();
            }

            if (questions.size() >= count) {
                return new ArrayList<>(questions.values()).subList(0, count);
            }
            System.err.println("Quiz generation attempt " + attempt + ": " + lastProblem);
        }
        throw new IllegalStateException("No complete quiz after " + MAX_ATTEMPTS + " attempts: " + lastProblem);
    }

    /**
     * Reads the questions in a reply. Accepts {"Quiz": [...]} or a single question object.
     * Questions with a missing or blank field, or a repeated answer option, are left out.
     * @param reply the model's reply
     * @return the valid questions, which may be none
     * @throws IllegalArgumentException if the reply is not JSON of either shape
     */
    public static List<Question> parseQuestions(String reply) {
        JSONObject json = parseObject(reply);

        JSONArray array = json.optJSONArray("Quiz");
        if (array == null) {
            array = json.optJSONArray("quiz");
        }
        if (array == null) {
            if (!json.has("question")) {
                throw new IllegalArgumentException("Reply has no Quiz array");
            }
            array = new JSONArray().put(json);
        }

        List<Question> questions = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String text = field(item, "question");
            String correct = field(item, "correctAnswer");
            String wrong1 = field(item, "incorrectAnswer1");
            String wrong2 = field(item, "incorrectAnswer2");
            String wrong3 = field(item, "incorrectAnswer3");
            if (text == null || correct == null || wrong1 == null || wrong2 == null || wrong3 == null) {
                continue;
            }
            long options = List.of(correct, wrong1, wrong2, wrong3).stream()
                    .map(QuizGenerator::normalise).distinct().count();
            if (options == 4) {
                questions.add(new Question(0, text, correct, wrong1, wrong2, wrong3));
            }
        }
        return questions;
    }

    /**
     * Reads the quiz timer from a reply, using 30 seconds a question if it is missing or implausible.
     * @param reply the model's reply
     * @param questionCount the number of questions in the quiz
     * @return the timer in seconds
     */
    public static int parseTimer(String reply, int questionCount) {
        int fallback = questionCount * DEFAULT_SECONDS_PER_QUESTION;
        try {
            JSONObject json = parseObject(reply);
            JSONArray array = json.optJSONArray("Quiz");
            if (array == null) {
                array = json.optJSONArray("quiz");
            }
            JSONObject timer = array == null ? json : array.getJSONObject(0);
            int seconds = timer.getInt("timerSeconds");
            boolean plausible = seconds >= questionCount * MIN_SECONDS_PER_QUESTION
                    && seconds <= questionCount * MAX_SECONDS_PER_QUESTION;
            return plausible ? seconds : fallback;
        } catch (IllegalArgumentException | JSONException e) {
            return fallback;
        }
    }

    /**
     * Reads a quiz title from a plain text reply: the first quoted text, else the first line.
     * @param reply the model's reply
     * @param fallback the title to use if the reply is empty
     * @return the title
     */
    public static String parseTitle(String reply, String fallback) {
        String text = reply == null ? "" : reply.strip();
        Matcher quoted = QUOTED.matcher(text);
        String title = quoted.find() ? quoted.group(1) : text.lines().findFirst().orElse("");
        return title.isBlank() ? fallback.strip() : title.strip();
    }

    private static JSONObject parseObject(String reply) {
        if (reply == null || reply.isBlank()) {
            throw new IllegalArgumentException("Reply is empty");
        }
        try {
            return new JSONObject(reply);
        } catch (JSONException e) {
            throw new IllegalArgumentException("Reply is not valid JSON: " + e.getMessage(), e);
        }
    }

    /** Returns a field as trimmed text, or null if it is absent, blank, a placeholder or not a simple value. */
    private static String field(JSONObject item, String key) {
        Object value = item.opt(key);
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean)) {
            return null;
        }
        String text = value.toString().strip();
        return text.isEmpty() || text.equals("...") ? null : text;
    }

    private static String normalise(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
