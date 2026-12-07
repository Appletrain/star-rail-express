// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.client.chat;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.ArrayList;
import java.util.List;
public class ChatDialogueData {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public String id = "";
    public String title = "";
    public List<DialogueLine> lines = new ArrayList<>();
    public void normalize() {
        if (id == null) id = "";
        if (title == null) title = "";
        if (lines == null) {
            lines = new ArrayList<>();
            return;
        }
        List<DialogueLine> normalizedLines = new ArrayList<>(lines.size());
        for (DialogueLine line : lines) {
            if (line == null) continue;
            line.normalize();
            normalizedLines.add(line);
        }
        lines = normalizedLines;
    }
    public static class DialogueLine {
        public String speaker = "";
        public String text = "";
        public String color = "";
        public String command = "";
        public String commandSide = "client";
        public List<DialogueChoice> choices = new ArrayList<>();
        public DialogueLine() {}
        public DialogueLine(String speaker, String text, String color, String command) {
            this.speaker = speaker;
            this.text = text;
            this.color = color;
            this.command = command;
        }
        public DialogueLine(String speaker, String text, String color, String command, String commandSide) {
            this.speaker = speaker;
            this.text = text;
            this.color = color;
            this.command = command;
            this.commandSide = commandSide;
        }
        public DialogueLine(String speaker, String text, String color, String command, List<DialogueChoice> choices) {
            this.speaker = speaker;
            this.text = text;
            this.color = color;
            this.command = command;
            this.choices = choices;
        }
        public void normalize() {
            if (speaker == null) speaker = "";
            if (text == null) text = "";
            if (color == null) color = "";
            if (command == null) command = "";
            if (command.startsWith("server:")) {
                command = command.substring("server:".length()).trim();
                commandSide = "server";
            } else if (command.startsWith("client:")) {
                command = command.substring("client:".length()).trim();
                commandSide = "client";
            }
            if (commandSide == null || commandSide.isEmpty()) {
                commandSide = "client";
            } else {
                commandSide = commandSide.toLowerCase();
                if (!commandSide.equals("client") && !commandSide.equals("server")) { commandSide = "client"; }
            }
            if (choices == null) {
                choices = new ArrayList<>();
                return;
            }
            List<DialogueChoice> normalizedChoices = new ArrayList<>(choices.size());
            for (DialogueChoice choice : choices) {
                if (choice == null) continue;
                choice.normalize();
                normalizedChoices.add(choice);
            }
            choices = normalizedChoices;
        }
        public boolean hasChoices() { return choices != null && !choices.isEmpty(); }
        public boolean runsOnServer() { return "server".equals(commandSide); }
        public int parseColor() {
            if (color == null || color.isEmpty()) return 0xFFFFFF;
            try {
                String hex = color.startsWith("#") ? color.substring(1) : color;
                return Integer.parseUnsignedInt(hex, 16) & 0xFFFFFF;
            } catch (NumberFormatException e) { return 0xFFFFFF; }
        }
    }
    public static class DialogueChoice {
        public String text = "";
        public String command = "";
        public String commandSide = "client";
        public String nextDialogue = "";
        public int nextLine = -1;
        public DialogueChoice() {}
        public DialogueChoice(String text, String command, String nextDialogue, int nextLine) {
            this.text = text;
            this.command = command;
            this.nextDialogue = nextDialogue;
            this.nextLine = nextLine;
        }
        public DialogueChoice(String text, String command, String commandSide, String nextDialogue, int nextLine) {
            this.text = text;
            this.command = command;
            this.commandSide = commandSide;
            this.nextDialogue = nextDialogue;
            this.nextLine = nextLine;
        }
        public void normalize() {
            if (text == null) text = "";
            if (command == null) command = "";
            if (command.startsWith("server:")) {
                command = command.substring("server:".length()).trim();
                commandSide = "server";
            } else if (command.startsWith("client:")) {
                command = command.substring("client:".length()).trim();
                commandSide = "client";
            }
            if (commandSide == null || commandSide.isEmpty()) {
                commandSide = "client";
            } else {
                commandSide = commandSide.toLowerCase();
                if (!commandSide.equals("client") && !commandSide.equals("server")) { commandSide = "client"; }
            }
            if (nextDialogue == null) nextDialogue = "";
            if (nextLine < -1) nextLine = -1;
        }
        public boolean opensDialogue() { return nextDialogue != null && !nextDialogue.isEmpty(); }
        public boolean runsOnServer() { return "server".equals(commandSide); }
    }
}
