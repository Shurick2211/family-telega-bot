package org.nimko.com.bot;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The local model's own recent dialog per chat. Kept in memory and apart from the shared chat
 * context, so the external AI never receives it. Lost on restart.
 */
class LamaMemory {

  private static final int MAX_LINES = 12;
  private static final Duration TTL = Duration.ofHours(3);

  private final Map<Long, Deque<Line>> chats = new ConcurrentHashMap<>();

  /** Returns the lines in the same JSON shape as the shared chat context. */
  List<String> recent(final Long chatId) {
    final Instant oldest = Instant.now().minus(TTL);
    final Deque<Line> lines = chats.getOrDefault(chatId, new ArrayDeque<>());
    synchronized (lines) {
      return lines.stream().filter(l -> l.at().isAfter(oldest)).map(Line::json).toList();
    }
  }

  void add(final Long chatId, final String author, final String question, final String answer) {
    final Deque<Line> lines = chats.computeIfAbsent(chatId, id -> new ArrayDeque<>());
    synchronized (lines) {
      lines.add(line(author, question));
      lines.add(line("Лама", answer));
      while (lines.size() > MAX_LINES) {
        lines.removeFirst();
      }
    }
  }

  private static Line line(final String name, final String message) {
    final String json = JsonNodeFactory.instance.objectNode()
        .put("name", name)
        .put("message", message)
        .toString();
    return new Line(Instant.now(), json);
  }

  private record Line(Instant at, String json) {
  }
}
