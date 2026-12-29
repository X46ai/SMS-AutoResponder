package org.smsautomation.app.engine;

import java.util.*;
import java.util.function.IntPredicate;

/** Thompson NFA. One active bit per state, no recursive backtracking. */
public final class SafeRegex {
  private static final int ACCEPT = 0, SPLIT = 1, START = 2, END = 3, CHAR = 4;

  private static final class Node {
    int kind, a, b;
    IntPredicate predicate;

    Node(int k, int a, int b, IntPredicate p) {
      kind = k;
      this.a = a;
      this.b = b;
      predicate = p;
    }
  }

  private final List<Node> nodes = new ArrayList<>();
  private final int[] pattern;
  private final boolean sensitive;
  private int pos, root;
  private int budget;

  private interface Fragment {
    int link(int next);
  }

  public SafeRegex(String s, boolean sensitive) {
    if (s.isEmpty() || s.length() > 512) throw new IllegalArgumentException();
    this.sensitive = sensitive;
    pattern = s.codePoints().toArray();
    add(ACCEPT, 0, 0, null);
    root = expression(0).link(0);
    if (pos != pattern.length) throw new IllegalArgumentException();
  }

  private int add(int k, int a, int b, IntPredicate p) {
    if (nodes.size() >= 1024) throw new IllegalArgumentException();
    nodes.add(new Node(k, a, b, p));
    return nodes.size() - 1;
  }

  private boolean eat(int c) {
    if (pos >= pattern.length || pattern[pos] != c) return false;
    pos++;
    return true;
  }

  private int take() {
    if (pos == pattern.length) throw new IllegalArgumentException();
    return pattern[pos++];
  }

  private Fragment expression(int depth) {
    if (depth > 32) throw new IllegalArgumentException();
    Fragment f = sequence(depth);
    while (eat('|')) {
      Fragment left = f, right = sequence(depth);
      f = n -> add(SPLIT, left.link(n), right.link(n), null);
    }
    return f;
  }

  private Fragment sequence(int depth) {
    List<Fragment> parts = new ArrayList<>();
    while (pos < pattern.length && pattern[pos] != ')' && pattern[pos] != '|') {
      Fragment item = atom(depth);
      if (eat('?')) parts.add(n -> add(SPLIT, item.link(n), n, null));
      else if (eat('*') || eat('+')) {
        boolean plus = pattern[pos - 1] == '+';
        parts.add(
            n -> {
              int loop = add(SPLIT, 0, n, null);
              int first = item.link(loop);
              nodes.get(loop).a = first;
              return plus ? first : loop;
            });
      } else parts.add(item);
    }
    if (parts.isEmpty()) throw new IllegalArgumentException();
    return n -> {
      for (int i = parts.size() - 1; i >= 0; i--) n = parts.get(i).link(n);
      return n;
    };
  }

  private int fold(int c) {
    return sensitive ? c : Character.toLowerCase(Character.toUpperCase(c));
  }

  private Fragment atom(int depth) {
    if (eat('(')) {
      Fragment f = expression(depth + 1);
      if (!eat(')')) throw new IllegalArgumentException();
      return f;
    }
    if (eat('^')) return n -> add(START, n, 0, null);
    if (eat('$')) return n -> add(END, n, 0, null);
    IntPredicate test;
    if (eat('.')) test = c -> c != '\n' && c != '\r';
    else if (eat('[')) {
      boolean invert = eat('^');
      List<IntPredicate> set = new ArrayList<>();
      while (!eat(']')) {
        if (eat('\\')) set.add(escape());
        else {
          int low = fold(take());
          int high =
              pos + 1 < pattern.length && pattern[pos + 1] != ']' && eat('-') ? fold(take()) : low;
          if (high < low) throw new IllegalArgumentException();
          set.add(c -> fold(c) >= low && fold(c) <= high);
        }
      }
      if (set.isEmpty()) throw new IllegalArgumentException();
      test =
          c -> {
            for (IntPredicate p : set) if (p.test(c)) return !invert;
            return invert;
          };
    } else if (eat('\\')) test = escape();
    else {
      int c = take();
      if ("*+?{}]".indexOf(c) >= 0) throw new IllegalArgumentException();
      test = x -> fold(x) == fold(c);
    }
    return n -> add(CHAR, n, 0, test);
  }

  private IntPredicate escape() {
    int e = take();
    return switch (e) {
      case 'd' -> Character::isDigit;
      case 's' -> Character::isWhitespace;
      case 'w' -> c -> Character.isLetterOrDigit(c) || c == '_';
      case 'n' -> c -> c == '\n';
      case 't' -> c -> c == '\t';
      case 'r' -> c -> c == '\r';
      default -> {
        if (Character.isLetterOrDigit(e)) throw new IllegalArgumentException();
        yield c -> c == e;
      }
    };
  }

  public boolean find(String text) {
    BitSet current = new BitSet(), next = new BitSet(), seen = new BitSet();
    int[] stack = new int[nodes.size() * 2 + 1];
    budget = 2_000_000;
    for (int i = 0; ; ) {
      int c = i < text.length() ? text.codePointAt(i) : -1;
      current.set(root);
      seen.clear();
      next.clear();
      int size = 0;
      for (int j = current.nextSetBit(0); j >= 0; j = current.nextSetBit(j + 1)) stack[size++] = j;
      while (size > 0) {
        int j = stack[--size];
        if (seen.get(j)) continue;
        if (--budget < 0) throw new IllegalArgumentException();
        seen.set(j);
        Node v = nodes.get(j);
        switch (v.kind) {
          case ACCEPT:
            return true;
          case SPLIT:
            stack[size++] = v.a;
            stack[size++] = v.b;
            break;
          case START:
            if (i == 0) stack[size++] = v.a;
            break;
          case END:
            if (c == -1) stack[size++] = v.a;
            break;
          case CHAR:
            if (c != -1 && v.predicate.test(c)) next.set(v.a);
            break;
        }
      }
      if (c == -1) return false;
      i += Character.charCount(c);
      BitSet t = next;
      next = current;
      current = t;
    }
  }
}
