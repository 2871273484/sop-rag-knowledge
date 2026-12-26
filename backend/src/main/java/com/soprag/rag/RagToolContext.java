package com.soprag.rag;

import com.soprag.model.vo.chat.ChatStepVO;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import org.springframework.ai.chat.model.ToolContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 单次问答上下文。ChatClient 调工具时可能换线程，所以工具入口要能从 ToolContext 把同一份状态接回来。
 */
public final class RagToolContext {

    public static final String KEY = "ragState";

    private static final ThreadLocal<State> HOLDER = new ThreadLocal<>();

    private RagToolContext() {
    }

    public static void begin(String question) {
        State state = new State();
        state.question = question;
        state.evalQuestion = question;
        state.currentQuery = question;
        HOLDER.set(state);
    }

    public static State current() {
        return HOLDER.get();
    }

    public static State require() {
        State state = HOLDER.get();
        if (state == null) {
            state = new State();
            HOLDER.set(state);
        }
        return state;
    }

    public static void attach(State state) {
        if (state != null) {
            HOLDER.set(state);
        }
    }

    public static void bind(ToolContext toolContext) {
        if (current() != null) {
            return;
        }
        if (toolContext == null || toolContext.getContext() == null) {
            return;
        }
        Object value = toolContext.getContext().get(KEY);
        if (value instanceof State state) {
            attach(state);
        }
    }

    public static void step(String type, String title, String detail) {
        State state = current();
        if (state == null) {
            return;
        }
        ChatStepVO step = new ChatStepVO();
        step.setType(type);
        step.setTitle(title);
        step.setDetail(detail);
        state.steps.add(step);
        if (state.listener != null) {
            state.listener.accept(step);
        }
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static class State {
        public String question;
        public String evalQuestion;
        public String history;
        public String currentQuery;
        public RetrieveResultVO lastRetrieve;
        public List<RetrieveHitVO> hits = new ArrayList<>();
        public EvalResult lastEval;
        public int rewriteCount;
        public int retrieveRound;
        public int retrieveSeq;
        public int evaluatedSeq;
        public boolean toolInvoked;
        public boolean rewriteHalted;
        public List<ChatStepVO> steps = new ArrayList<>();
        public Consumer<ChatStepVO> listener;
        public List<Long> allowedDocumentIds;
    }
}
