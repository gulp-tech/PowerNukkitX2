package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/**
 * {@code //calc <expression>} — evaluate arithmetic like WorldEdit's //calc.
 * Supports + - * / % ^, parentheses, the variables {@code x y z} (your feet
 * position), constants {@code pi e} and functions: abs sqrt cbrt floor ceil
 * round sign min max pow sin cos tan asin acos atan atan2 log log10 exp hypot.
 */
public class CalcCommand extends FeCommand {
    public CalcCommand() { super("calc", "Evaluate a math expression (x, y, z = your position).");
        params(txt("expression", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //calc <expression>   e.g. //calc (2+3)*4");
        String expr = String.join(" ", args);
        double v = eval(expr, p.getX(), p.getY(), p.getZ());
        p.sendMessage("§dFastEdit §7| §f" + expr + " §7= §a" + format(v));
        return true;
    }

    static String format(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return String.valueOf(v);
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        return String.valueOf(Math.rint(v * 1e6) / 1e6);
    }

    /** Package-visible for headless tests. */
    static double eval(String expr, double x, double y, double z) {
        Parser ps = new Parser(expr, x, y, z);
        double v = ps.expression();
        ps.end();
        return v;
    }

    private static final class Parser {
        private final String s;
        private final double x, y, z;
        private int i;

        Parser(String s, double x, double y, double z) {
            this.s = s == null ? "" : s;
            this.x = x; this.y = y; this.z = z;
        }

        double expression() {
            double v = term();
            for (;;) {
                skip();
                if (peek() == '+') { i++; v += term(); }
                else if (peek() == '-') { i++; v -= term(); }
                else return v;
            }
        }

        private double term() {
            double v = unary();
            for (;;) {
                skip();
                char c = peek();
                if (c == '*') { i++; v *= unary(); }
                else if (c == '/') { i++; v /= unary(); }
                else if (c == '%') { i++; v %= unary(); }
                else return v;
            }
        }

        private double unary() {
            skip();
            if (peek() == '-') { i++; return -unary(); }
            if (peek() == '+') { i++; return unary(); }
            return power();
        }

        private double power() {
            double base = primary();
            skip();
            if (peek() == '^') { i++; return Math.pow(base, unary()); }
            return base;
        }

        private double primary() {
            skip();
            char c = peek();
            if (c == '(') {
                i++;
                double v = expression();
                skip();
                if (peek() != ')') throw err("expected ')'");
                i++;
                return v;
            }
            if (Character.isDigit(c) || c == '.') return number();
            if (Character.isLetter(c) || c == '_') return identOrCall();
            throw err("unexpected character '" + c + "'");
        }

        private double identOrCall() {
            int start = i;
            while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
            String name = s.substring(start, i).toLowerCase();
            skip();
            if (peek() == '(') {
                i++;
                double a1 = expression();
                skip();
                double a2 = Double.NaN;
                boolean two = false;
                if (peek() == ',') {
                    i++;
                    a2 = expression();
                    two = true;
                    skip();
                }
                if (peek() != ')') throw err("expected ')' after " + name + "(...)");
                i++;
                return call(name, a1, a2, two);
            }
            return switch (name) {
                case "x" -> x;
                case "y" -> y;
                case "z" -> z;
                case "pi", "π" -> Math.PI;
                case "e" -> Math.E;
                default -> throw err("unknown name '" + name + "'");
            };
        }

        private double call(String name, double a, double b, boolean two) {
            return switch (name) {
                case "abs" -> Math.abs(a);
                case "sqrt" -> Math.sqrt(a);
                case "cbrt" -> Math.cbrt(a);
                case "floor" -> Math.floor(a);
                case "ceil" -> Math.ceil(a);
                case "round" -> Math.round(a);
                case "sign" -> Math.signum(a);
                case "sin" -> Math.sin(a);
                case "cos" -> Math.cos(a);
                case "tan" -> Math.tan(a);
                case "asin" -> Math.asin(a);
                case "acos" -> Math.acos(a);
                case "atan" -> Math.atan(a);
                case "log" -> Math.log(a);
                case "log10" -> Math.log10(a);
                case "exp" -> Math.exp(a);
                case "min" -> two ? Math.min(a, b) : throw1(name);
                case "max" -> two ? Math.max(a, b) : throw1(name);
                case "pow" -> two ? Math.pow(a, b) : throw1(name);
                case "atan2" -> two ? Math.atan2(a, b) : throw1(name);
                case "hypot" -> two ? Math.hypot(a, b) : throw1(name);
                default -> throw err("unknown function '" + name + "'");
            };
        }

        private static double throw1(String name) {
            throw new IllegalArgumentException("calc: " + name + " needs two arguments");
        }

        private double number() {
            int start = i;
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
            if (peek() == '.') {
                i++;
                while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
            }
            if (peek() == 'e' || peek() == 'E') {
                int save = i;
                i++;
                if (peek() == '+' || peek() == '-') i++;
                if (i < s.length() && Character.isDigit(s.charAt(i))) {
                    while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
                } else {
                    i = save;
                }
            }
            try {
                return Double.parseDouble(s.substring(start, i));
            } catch (NumberFormatException e) {
                throw err("bad number '" + s.substring(start, i) + "'");
            }
        }

        private void skip() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private char peek() {
            return i < s.length() ? s.charAt(i) : '\0';
        }

        void end() {
            skip();
            if (i < s.length()) throw err("unexpected '" + s.charAt(i) + "'");
        }

        private IllegalArgumentException err(String msg) {
            return new IllegalArgumentException("calc error at " + (i + 1) + ": " + msg);
        }
    }
}
