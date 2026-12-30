package com.example.quizapp.Models;

import io.github.ollama4j.OllamaAPI;
import io.github.ollama4j.exceptions.OllamaBaseException;
import io.github.ollama4j.models.response.OllamaResult;
import io.github.ollama4j.utils.OptionsBuilder;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * OllamaResponse class allows questions to be sent to LLMs in a synchronous way.
 * This API corresponds to the completion API.
 * Need to choose the LLM that is available locally
 */
public class OllamaResponse {

    static final String LLAMA = "llama3.2";
    private static final int HTTP_OK = 200;
    static final String host = "http://localhost:11434/";
    private String prompt;
    private OllamaAPI ollamaAPI;

    /**
     * The constructor for the Ollama response
     * @param prompt the prompt to be sent to the Ollama AI
     */
    public OllamaResponse(String prompt) {
        this.prompt = prompt;
        ollamaAPI = new OllamaAPI(host);
    }

    /**
     * Uses the Ollama4j API to generate a response to the prompt sent
     * @return String representing the response from LLM as long as HTTP response is 200 ok and response not null
     * @throws OllamaBaseException
     * @throws IOException
     * @throws InterruptedException
     */
    public String ollamaReturnResponse() throws OllamaBaseException, IOException, InterruptedException {
        OllamaAPI ollamaAPI = new OllamaAPI(host);
        ollamaAPI.setRequestTimeoutSeconds(120);


        OllamaResult result =
                ollamaAPI.generate(LLAMA, prompt, false, new OptionsBuilder().build());
        if (result.getHttpStatusCode()==HTTP_OK) { //If the HTTP status is ok
            if (result != null) {
                return result.getResponse();
            }
        }
        return null;
    }

    /**
     * Sends the prompt with Ollama's JSON format turned on, so the reply is constrained to JSON.
     * The reply can still be cut short or miss fields, so it needs checking.
     * Calls the HTTP API directly because ollama4j 1.0.100 cannot read chat replies from current Ollama.
     * @return the reply text
     * @throws IOException if Ollama cannot be reached or returns an error
     * @throws InterruptedException
     */
    public String ollamaReturnJsonResponse() throws IOException, InterruptedException {
        String body = new JSONObject()
                .put("model", LLAMA)
                .put("prompt", prompt)
                .put("format", "json")
                .put("stream", false)
                .toString();
        HttpRequest request = HttpRequest.newBuilder(URI.create(host + "api/generate"))
                .timeout(Duration.ofSeconds(120))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != HTTP_OK) {
            throw new IOException("Ollama returned HTTP " + response.statusCode() + ": " + response.body());
        }
        return new JSONObject(response.body()).getString("response");
    }

}


