package com.devisri.citewise;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * A stand-in for Groq. A router decides the reply from the prompt (so one fake can play the planner, the
 * note extractor and the writer), and every prompt is remembered. Safe to call from many threads.
 */
public final class FakeChatModel implements ChatModel {

    private final Function<Prompt, Object> router;
    private final List<Prompt> prompts = Collections.synchronizedList(new ArrayList<>());

    /** The router returns a String (the reply text) or a RuntimeException (thrown, like a failed HTTP call). */
    public FakeChatModel(Function<Prompt, Object> router) {
        this.router = router;
    }

    public static FakeChatModel replying(String text) {
        return new FakeChatModel(p -> text);
    }

    public static FakeChatModel failing(RuntimeException e) {
        return new FakeChatModel(p -> e);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        Object next = router.apply(prompt);
        if (next instanceof RuntimeException e) {
            throw e;
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage((String) next))));
    }

    public List<Prompt> prompts() {
        return prompts;
    }

    public static String systemText(Prompt p) {
        return p.getSystemMessage().getText();
    }

    public static String userText(Prompt p) {
        return p.getUserMessage().getText();
    }
}
