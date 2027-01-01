package com.pcptoolkit.sandbox.utils;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

public class TrieTreeRegressionTest {
    private static String reference(List<String> rules, String input) {
        String best = null;
        for (String word : rules) {
            if (!word.isEmpty() && input.startsWith(word)
                    && (best == null || word.length() <= best.length())) {
                best = word;
            }
        }
        return best;
    }

    @Test public void duplicateEmptyAndShortestPrefixSemanticsArePreserved() {
        TrieTree tree = new TrieTree();
        tree.addAll(Arrays.asList("", "/data/game/lib", "/data/game", "/data", "/storage"));
        assertEquals("/data", tree.search("/data/game/lib/example.so"));
        assertEquals("/data", tree.search("/database"));
        assertEquals("/storage", tree.search("/storage"));
        assertNull(tree.search("/stor"));
        assertNull(tree.search(""));
        assertNull(tree.search("/unknown"));

        String replacement = new String("/data");
        tree.add(replacement);
        assertSame(replacement, tree.search("/data/game"));
    }

    @Test public void handlesManySiblingsAndUtf16Paths() {
        TrieTree tree = new TrieTree();
        for (int i = 0; i < 256; i++) {
            tree.add("/root/" + (char) i + "/file");
        }
        for (int i = 0; i < 256; i++) {
            String word = "/root/" + (char) i + "/file";
            assertEquals(word, tree.search(word + "/suffix"));
        }
        tree.add("/media/\u4e2d\u6587");
        tree.add("/media/\ud83d\ude00");
        assertEquals("/media/\u4e2d\u6587", tree.search("/media/\u4e2d\u6587/1"));
        assertEquals("/media/\ud83d\ude00", tree.search("/media/\ud83d\ude00/1"));
        assertNull(tree.search("/root/\u0100/file"));
    }

    @Test public void iterativeTraversalHandlesLongPath() {
        char[] chars = new char[5000];
        Arrays.fill(chars, 'a');
        String path = "/" + new String(chars);
        TrieTree tree = new TrieTree();
        tree.add(path);
        assertEquals(path, tree.search(path + "/save"));
        assertNull(tree.search(path.substring(0, path.length() - 1)));
        tree.add("/a");
        assertEquals("/a", tree.search(path));
    }

    @Test public void randomizedInsertionsAndQueriesMatchReference() {
        TrieTree tree = new TrieTree();
        List<String> rules = new ArrayList<>();
        Random random = new Random(1601);
        for (int i = 0; i < 1600; i++) {
            StringBuilder builder = new StringBuilder();
            int length = random.nextInt(25);
            for (int j = 0; j < length; j++) {
                builder.append("abc/012\u51b0".charAt(random.nextInt(8)));
            }
            String word = builder.toString();
            if (i % 3 == 0) {
                tree.add(word);
                rules.add(word);
            }
            assertEquals(reference(rules, word), tree.search(word));
            String existing = rules.get(random.nextInt(rules.size()));
            String query = existing + word;
            assertEquals(reference(rules, query), tree.search(query));
        }
    }
}
