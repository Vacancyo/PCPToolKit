package com.pcptoolkit.sandbox.utils;

import java.util.List;

public class TrieTree {
    private final TrieNode root = new TrieNode('\0');

    private static class TrieNode {
        final char content;
        String word;
        TrieNode firstChild;
        TrieNode nextSibling;

        TrieNode(char content) {
            this.content = content;
        }

        TrieNode nextNode(char content) {
            for (TrieNode c = firstChild; c != null; c = c.nextSibling) {
                if (c.content == content) return c;
            }
            return null;
        }

        void addChild(TrieNode child) {
            child.nextSibling = firstChild;
            firstChild = child;
        }
    }

    public void add(String word) {
        TrieNode current = root;
        for (int i = 0; i < word.length(); i++) {
            char content = word.charAt(i);
            TrieNode next = current.nextNode(content);
            if (next == null) {
                next = new TrieNode(content);
                current.addChild(next);
            }
            current = next;
        }
        if (!word.isEmpty()) current.word = word;
    }

    public void addAll(List<String> words) {
        for (String word : words) add(word);
    }

    public String search(String word) {
        TrieNode current = root;
        for (int i = 0; i < word.length(); i++) {
            current = current.nextNode(word.charAt(i));
            if (current == null) return null;
            // Preserve shortest matching prefix
            if (current.word != null) return current.word;
        }
        return null;
    }
}
