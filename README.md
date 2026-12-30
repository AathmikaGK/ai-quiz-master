# AI Quiz Master

A desktop app that writes multiple-choice quizzes with a language model running on your own computer.

**[Try the browser demo](https://aathmikagk.github.io/ai-quiz-master/)** (pre-generated questions; the model is not run in the browser)

This was a team project for CAB302 at QUT. This repository is a fork of the [original team repository](https://github.com/FindabhairDoolan/CAB302-AI-repo).

![Home: browse and search quizzes](docs/screenshots/home.png)

## Features

- Generate a quiz of 5 to 25 questions by choosing the subject, year level, topic and difficulty
- Take it in practice mode with no time limit, or in timed exam mode
- Browse and search quizzes shared by other users
- Edit the questions in quizzes you created
- Review past attempts and scores, and retake a quiz
- Download a quiz as a text file

## How generation works

The app asks Ollama for JSON, then checks each question: all fields present, four different answers and no exact repeats. If a reply is unusable or short of questions, it asks again, up to five attempts. Nothing is saved until the quiz is complete.

These checks cover the format, not whether an answer is true. Llama 3.2 is a small model and does get facts wrong, so review a quiz in the editor before relying on it.

## Built with

Java 21, JavaFX, SQLite, Ollama with Llama 3.2, Maven and JUnit 5

## Run locally

You need Java 21 and Maven. To generate quizzes you also need [Ollama](https://ollama.com). The rest of the app works without it.

1. Download the model, and keep Ollama running:

   ```bash
   ollama pull llama3.2
   ```

2. Start the app:

   ```bash
   mvn compile exec:java -Dexec.mainClass=com.example.quizapp.Main
   ```

Generation speed depends on your computer. On an Apple M5, 5 questions took about 8 to 14 seconds and 25 questions took up to a little over 2 minutes.

3. Sign up in the app. Your data is saved in `quizApp.db` in the project folder.

Run the tests with:

```bash
mvn test
```

To also run real generations against Ollama (about 10 minutes on an Apple M5):

```bash
mvn test -Dtest=QuizGeneratorLiveTest -Dollama.live=true
```

## Screenshots

These use the sample quizzes included in the code.

**Taking a quiz**

![Taking a quiz](docs/screenshots/quiz.png)

**Quiz history and scores**

![Quiz history and scores](docs/screenshots/history.png)

**My quizzes**

![My quizzes](docs/screenshots/my-quizzes.png)

**Create a quiz**

![Create a quiz](docs/screenshots/create-quiz.png)

**Sign in**

![Sign in](docs/screenshots/login.png)
