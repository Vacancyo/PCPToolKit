package com.pcptoolkit.sandbox.utils;

import java.util.ArrayList;
import java.util.List;

public class TrieTree {
    private final TrieNode root = new TrieNode('\0');

    private static class TrieNode {
        final char content;
        String word;
        // Allocate children only if another character follows.
        List<TrieNode> children;

        TrieNode(char content) {
            this.content = content;
        }

        TrieNode nextNode(char content) {
            if (children != null) {
                for (int i = 0; i < children.size(); i++) {
                    TrieNode child = children.get(i);
                    if (child.content == content) return child;
                }
            }
            return null;
        }

        void addChild(TrieNode child) {
            if (children == null) children = new ArrayList<>(2);
            children.add(child);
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
            // Preserve shortest matching prefix (not longest).
            if (current.word != null) return current.word;
        }
        return null;
    }
}
