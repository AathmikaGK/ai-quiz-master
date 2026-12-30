package com.example.quizapp;

import com.example.quizapp.Models.OllamaResponse;
import com.example.quizapp.Models.Question;
import com.example.quizapp.Models.QuizGenerator;
import com.example.quizapp.utils.QuizManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real generations against a local Ollama with llama3.2. Skipped unless asked for:
 * mvn test -Dtest=QuizGeneratorLiveTest -Dollama.live=true
 */
@EnabledIfSystemProperty(named = "ollama.live", matches = "true")
public class QuizGeneratorLiveTest {

    private static final String[][] CHOICES = {
            {"fractions", "Year 5", "Mathematics", "Medium"},
            {"the water cycle", "Year 3", "Science", "Easy"},
            {"World War One", "Year 10", "Social Science", "Hard"},
            {"poetry", "Year 8", "English", "Medium"},
            {"computer networks", "Year 12", "Information Technology", "Hard"}
    };

    @Test
    public void repeatedGenerationsSucceed() {
        List<String> failures = new ArrayList<>();
        int[] sizes = {5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 10, 10, 10, 15, 20, 20, 20, 25, 25};

        for (int run = 0; run < sizes.length; run++) {
            String[] choice = CHOICES[run % CHOICES.length];
            QuizGenerator generator = new QuizGenerator(
                    prompt -> new OllamaResponse(prompt).ollamaReturnJsonResponse(),
                    prompt -> new OllamaResponse(prompt).ollamaReturnResponse());
            long start = System.nanoTime();
            try {
                QuizGenerator.GeneratedQuiz quiz = generator.generateQuiz(
                        sizes[run], choice[0], choice[1], "Australia", choice[2], choice[3]);
                assertEquals(sizes[run], quiz.questions().size());
                System.out.printf("LIVE run %d: %d questions, %.1fs, timer %d, title %s%n", run + 1,
                        sizes[run], (System.nanoTime() - start) / 1e9, quiz.timerSeconds(), quiz.title());
            } catch (Exception e) {
                failures.add("run " + (run + 1) + ": " + e);
                System.out.println("LIVE " + failures.get(failures.size() - 1));
            }
        }
        assertTrue(failures.isEmpty(), failures.toString());
    }

    @Test
    public void singleQuestionGenerationSucceeds() {
        for (int run = 0; run < 5; run++) {
            var question = QuizManager.generateSingleQuestionWithAI("""
                    Generate one multiple-choice question about fractions as a JSON object with the keys
                    "question", "correctAnswer", "incorrectAnswer1", "incorrectAnswer2", "incorrectAnswer3".
                    """, 1);
            assertTrue(question.map(Question::getQuizID).orElse(0) == 1, "run " + (run + 1));
        }
    }
}
