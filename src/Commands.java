package org.surfer.island;

import java.util.*;
import java.util.regex.*;

final class Commands {
  final String op, arg;

  Commands(String o, String a) {
    op = o;
    arg = a;
  }

  static String clean(String s) {
    return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
  }

  static String prefix(String s) {
    return s.trim()
        .replaceFirst(
            "(?i)^(?:(?:(?:hey |ok )?surfer|can you|could you|would you|please)[, ]+)+", "")
        .replaceFirst("[.?!]+$", "")
        .trim();
  }

  static List<Commands> parse(String spoken) {
    ArrayList<Commands> out = new ArrayList<>();
    String raw = prefix(spoken);
    while (!raw.isEmpty() && out.size() < 8) {
      Matcher note =
          Pattern.compile(
                  "(?i)^(?:take|make|create|write) (?:a |a new |new )?note(?: saying| that"
                      + " says)?[,: ]+(.+)$")
              .matcher(raw);
      if (note.matches()) {
        String body =
            note.group(1)
                .replaceFirst("(?i)^(?:(?:and )?then |and )(?:type|write|enter|dictate)[,: ]+", "");
        if (out.isEmpty()) out.add(new Commands("open", "notes"));
        out.add(new Commands("new", "new note"));
        out.add(new Commands("body", body));
        return out;
      }
      Matcher say =
          Pattern.compile("(?i)^(?:type(?: in| out)?|write|dictate|enter(?: text)?)[,: ]+(.+)$")
              .matcher(raw);
      if (say.matches() && !raw.matches("(?i)write (?:a )?(?:new )?note")) {
        boolean body = false;
        if (!out.isEmpty()) {
          Commands prev = out.get(out.size() - 1);
          if (prev.op.equals("open") && Apps.notes(Apps.key(prev.arg))) {
            out.add(new Commands("new", "new note"));
            body = true;
          } else if (prev.op.equals("new")) body = true;
        }
        out.add(
            new Commands(
                body ? "body" : "draft", say.group(1).replaceFirst("^[«“](.*)[»”]$", "$1")));
        return out;
      }
      String[] split =
          raw.split(
              "(?i)[, .]+(?:(?:and )?then |and )(?=(?:please |tap |click |press |select |type"
                  + " |write |scroll |swipe |go |open |launch |create |make |dictate |enter |take"
                  + " |back\\b|home\\b))",
              2);
      String x = clean(split[0]).replaceFirst(" please$", "");
      String op = "", arg = "";
      if (x.matches("(?:open|launch|start|go to) .+ (?:and|then|to) .+"))
        return Collections.emptyList();
      if (x.matches("(?:go )?(?:to )?(?:the )?home(?: screen)?")) op = "home";
      else if (x.matches("(?:go |navigate )?back")) op = "back";
      else if (x.matches("(?:open |show )?(?:recent apps|recents|app switcher)")) op = "recents";
      else if (x.matches(
          "(?:scroll|swipe)(?: (?:the )?(?:screen|page))?(?: to the)? (?:up|down|left|right)(?:"
              + " (?:once|please))?")) {
        String d = x.replaceFirst(" (?:once|please)$", "");
        d = d.substring(d.lastIndexOf(' ') + 1);
        if (x.startsWith("swipe"))
          d =
              switch (d) {
                case "up" -> "down";
                case "down" -> "up";
                case "left" -> "right";
                default -> "left";
              };
        op = d;
      } else if (x.matches("(?:(?:add|write|take|make|create|start|open) )?(?:a )?(?:new )?note")
          && !x.equals("open note")
          && !x.equals("note")) {
        if (out.isEmpty() && !x.equals("new note")) out.add(new Commands("open", "notes"));
        op = "new";
        arg = "new note";
      } else if (x.matches("(?:open|launch|start|go to) .+")) {
        op = "open";
        arg =
            x.substring(x.indexOf(' ') + 1)
                .replaceFirst("^to ", "")
                .replaceFirst("^the ", "")
                .replaceFirst(" (?:app|application)$", "");
      } else if (x.matches("(?:tap|click|press|select|hit) .+")) {
        op = "tap";
        arg =
            x.substring(x.indexOf(' ') + 1)
                .replaceFirst("^on ", "")
                .replaceFirst("^the ", "")
                .replaceFirst(" (?:button|icon)$", "");
        if (arg.equals("back") || arg.equals("home")) {
          op = arg;
          arg = "";
        }
      } else return Collections.emptyList();
      out.add(new Commands(op, arg));
      raw = split.length == 2 ? prefix(split[1]) : "";
    }
    if (!raw.isEmpty() || out.size() > 8) return Collections.emptyList();
    return out;
  }
}
