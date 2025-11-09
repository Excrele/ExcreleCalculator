package com.excrele;  // Our special namespace—everything lives here!

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

// Hey kid! This enum is like a label maker for math pieces. It says if something is a "+", a number, or "sqrt".
enum TokenType {
    ADD, SUB, MUL, DIV, POW, SQRT, LPAR, RPAR, VALUE;

    // Turns the type back into a string for debugging (like "+").
    public String toString() {
        switch (this) {
            case ADD: return "+";
            case SUB: return "-";
            case MUL: return "*";
            case DIV: return "/";
            case POW: return "^";
            case SQRT: return "sqrt";
            case LPAR: return "(";
            case RPAR: return ")";
            default: return "VALUE";  // Numbers or decimals.
        }
    }

    // Looks at a single char (like '+') and says what type it is.
    public static TokenType fromString(String s) {
        switch (s) {
            case "+": return ADD;
            case "-": return SUB;
            case "*": return MUL;
            case "/": return DIV;
            case "^": return POW;
            case "(": return LPAR;
            case ")": return RPAR;
            default: return VALUE;  // Digit or '.' for decimals.
        }
    }
}

// This class holds a "token"—a tiny piece of the expression, like the number "3.14" or the "+" sign.
class ScannedToken {
    private String expressionPiece;  // The actual text, like "3.14".
    private TokenType type;  // Its label, like VALUE.

    public ScannedToken(String exp, TokenType type) {
        this.expressionPiece = exp;
        this.type = type;
    }

    // For printing (we don't use much, but handy for debugging).
    public String toString() {
        return "(Expr:" + expressionPiece + ", Token:" + type + ")";
    }

    public TokenType type() { return type; }
    public String expression() { return expressionPiece; }
}

// The Scanner: Breaks the whole expression (like "2+sqrt(4)*3") into tokens.
// Think of it as chopping veggies before cooking.
class Scanner {
    private final String expression;  // The cleaned-up input.

    public Scanner(String expr) {
        this.expression = expr.replaceAll("\\s+", "");  // Remove spaces: "2 + 2" -> "2+2". Clean and simple!
    }

    // The magic chopper: Turns string into token list.
    public List<ScannedToken> scan() {
        List<ScannedToken> scannedExpr = new ArrayList<>();
        int i = 0;  // Our position in the string.
        int len = expression.length();

        while (i < len) {
            // Special check for "sqrt("—it's a function, not letters!
            if (i + 5 <= len && expression.substring(i, i + 4).equals("sqrt") && expression.charAt(i + 4) == '(') {
                scannedExpr.add(new ScannedToken("sqrt", TokenType.SQRT));
                i += 5;  // Skip past "sqrt(".
                continue;
            }

            char c = expression.charAt(i);
            TokenType type = TokenType.fromString("" + c);

            if (type != TokenType.VALUE) {
                // It's an operator or paren—add it quick.
                scannedExpr.add(new ScannedToken("" + c, type));
                i++;
                continue;
            }

            // Start of a number (maybe with decimal point).
            StringBuilder sb = new StringBuilder();
            while (i < len && (Character.isDigit(expression.charAt(i)) || expression.charAt(i) == '.')) {
                sb.append(expression.charAt(i));  // Build "3.14".
                i++;
            }
            scannedExpr.add(new ScannedToken(sb.toString(), TokenType.VALUE));  // Add the full number.
        }
        return scannedExpr;
    }

    // The brain: Evaluates the tokens. Handles parens and sqrt by simplifying step-by-step (recursive fun!).
    public double evaluate(List<ScannedToken> tokenizedExpression) throws Exception {
        if (tokenizedExpression.size() == 1) {
            // Just a lonely number? Done!
            return Double.parseDouble(tokenizedExpression.get(0).expression());
        }

        int size = tokenizedExpression.size();

        // Step 1: Hunt for sqrt (rightmost first, for nested like sqrt(sqrt(4))).
        int sqrtIdx = -1;
        for (int j = size - 1; j >= 0; j--) {
            if (tokenizedExpression.get(j).type() == TokenType.SQRT &&
                    j + 1 < size && tokenizedExpression.get(j + 1).type() == TokenType.LPAR) {
                sqrtIdx = j;
                break;
            }
        }
        if (sqrtIdx != -1) {
            // Find matching ) by counting parens.
            int parenCount = 1;
            int end = sqrtIdx + 2;
            while (end < size && parenCount > 0) {
                TokenType t = tokenizedExpression.get(end).type();
                if (t == TokenType.LPAR) parenCount++;
                else if (t == TokenType.RPAR) parenCount--;
                end++;
            }
            end--;
            if (parenCount != 0) throw new Exception("Mismatched parens in sqrt!");

            // Inner part, like the "16" in sqrt(16).
            List<ScannedToken> inner = new ArrayList<>();
            for (int k = sqrtIdx + 2; k < end; k++) {
                inner.add(tokenizedExpression.get(k));
            }
            double arg = evaluate(inner);  // Recurse: Solve inside first!
            if (arg < 0) throw new Exception("Square root of negative? Nope: " + arg);
            double res = Math.sqrt(arg);

            // Swap sqrt(...) with just the result, like magic.
            List<ScannedToken> newExpr = new ArrayList<>();
            for (int k = 0; k < sqrtIdx; k++) newExpr.add(tokenizedExpression.get(k));
            newExpr.add(new ScannedToken(String.valueOf(res), TokenType.VALUE));
            for (int k = end + 1; k < size; k++) newExpr.add(tokenizedExpression.get(k));
            return evaluate(newExpr);  // Recurse on simpler version.
        }

        // Step 2: Hunt for parens (rightmost first, for nested like ((2+3))).
        int parenIdx = -1;
        for (int j = size - 1; j >= 0; j--) {
            if (tokenizedExpression.get(j).type() == TokenType.LPAR) {
                parenIdx = j;
                break;
            }
        }
        if (parenIdx >= 0) {
            // Find matching ).
            int parenCount = 1;
            int end = parenIdx + 1;
            while (end < size && parenCount > 0) {
                TokenType t = tokenizedExpression.get(end).type();
                if (t == TokenType.LPAR) parenCount++;
                else if (t == TokenType.RPAR) parenCount--;
                end++;
            }
            end--;
            if (parenCount != 0) throw new Exception("Mismatched parentheses!");

            // Inner part, solve it.
            List<ScannedToken> inner = new ArrayList<>();
            for (int k = parenIdx + 1; k < end; k++) inner.add(tokenizedExpression.get(k));
            double value = evaluateSimpleExpression(inner);

            // Replace (inner) with just the value.
            List<ScannedToken> newExpr = new ArrayList<>();
            for (int k = 0; k < parenIdx; k++) newExpr.add(tokenizedExpression.get(k));
            newExpr.add(new ScannedToken(String.valueOf(value), TokenType.VALUE));
            for (int k = end + 1; k < size; k++) newExpr.add(tokenizedExpression.get(k));
            return evaluate(newExpr);  // Recurse!
        }

        // No more parens or sqrt? Do the simple math.
        return evaluateSimpleExpression(tokenizedExpression);
    }

    // Handles flat math like 2^3*4+1 (no parens). Follows order: ^ first (right-to-left), then * / (left-to-right), then + -.
    private double evaluateSimpleExpression(List<ScannedToken> expression) throws Exception {
        if (expression.size() == 1) return Double.parseDouble(expression.get(0).expression());

        // Exponents ^: Do rightmost first (e.g., 2^3^2 = 2^(3^2) = 512, not (2^3)^2=64).
        int powIdx = -1;
        int sz = expression.size();
        for (int j = sz - 1; j >= 1; j--) {  // Backwards!
            if (expression.get(j).type() == TokenType.POW) {
                powIdx = j;
                break;
            }
        }
        if (powIdx != -1) {
            double base = Double.parseDouble(expression.get(powIdx - 1).expression());
            double exp = Double.parseDouble(expression.get(powIdx + 1).expression());
            double ans = Math.pow(base, exp);  // Boom, exponent!
            List<ScannedToken> newExpr = new ArrayList<>();
            for (int k = 0; k < powIdx - 1; k++) newExpr.add(expression.get(k));
            newExpr.add(new ScannedToken(String.valueOf(ans), TokenType.VALUE));
            for (int k = powIdx + 2; k < sz; k++) newExpr.add(expression.get(k));
            return evaluateSimpleExpression(newExpr);  // Recurse.
        }

        // Multiplication and division: Leftmost first.
        int mulIdx = findOperator(expression, TokenType.MUL);
        int divIdx = findOperator(expression, TokenType.DIV);
        int opIdx = -1;
        if (mulIdx >= 0 && divIdx >= 0) opIdx = Math.min(mulIdx, divIdx);
        else opIdx = Math.max(mulIdx, divIdx);
        if (opIdx != -1) {
            double left = Double.parseDouble(expression.get(opIdx - 1).expression());
            double right = Double.parseDouble(expression.get(opIdx + 1).expression());
            double ans = (opIdx == mulIdx) ? left * right : (right == 0 ? throwDivZero() : left / right);
            List<ScannedToken> newExpr = replaceOp(expression, opIdx, ans);
            return evaluateSimpleExpression(newExpr);
        }

        // Addition and subtraction: Leftmost first.
        int addIdx = findOperator(expression, TokenType.ADD);
        int subIdx = findOperator(expression, TokenType.SUB);
        int opIdx2 = -1;
        if (addIdx >= 0 && subIdx >= 0) opIdx2 = Math.min(addIdx, subIdx);
        else opIdx2 = Math.max(addIdx, subIdx);
        if (opIdx2 != -1) {
            double left = Double.parseDouble(expression.get(opIdx2 - 1).expression());
            double right = Double.parseDouble(expression.get(opIdx2 + 1).expression());
            double ans = (opIdx2 == addIdx) ? left + right : left - right;
            List<ScannedToken> newExpr = replaceOp(expression, opIdx2, ans);
            return evaluateSimpleExpression(newExpr);
        }

        throw new Exception("Weird simple expression—check your math!");
    }

    // Helper: Finds first spot of an operator.
    private int findOperator(List<ScannedToken> expr, TokenType op) {
        for (int i = 0; i < expr.size(); i++) {
            if (expr.get(i).type() == op) return i;
        }
        return -1;
    }

    // Helper: Replaces op with result (left op right -> ans).
    private List<ScannedToken> replaceOp(List<ScannedToken> expr, int opIdx, double ans) {
        List<ScannedToken> newExpr = new ArrayList<>();
        int sz = expr.size();
        for (int k = 0; k < opIdx - 1; k++) newExpr.add(expr.get(k));
        newExpr.add(new ScannedToken(String.valueOf(ans), TokenType.VALUE));
        for (int k = opIdx + 2; k < sz; k++) newExpr.add(expr.get(k));
        return newExpr;
    }

    // Helper for div by zero.
    private double throwDivZero() throws ArithmeticException {
        throw new ArithmeticException("Division by zero—can't do that!");
    }
}

// Quick fixer for unary minus (like -3 at start or after ().
class Parser {
    private final List<ScannedToken> expression;

    public Parser(List<ScannedToken> expression) {
        this.expression = expression;
    }

    public List<ScannedToken> parse() {
        List<ScannedToken> fixed = new ArrayList<>();
        int i = 0;
        while (i < expression.size()) {
            // Spot unary - (only at start or after (, before number).
            if (i < expression.size() - 1 &&
                    expression.get(i).type() == TokenType.SUB &&
                    (i == 0 || expression.get(i - 1).type() == TokenType.LPAR) &&
                    expression.get(i + 1).type() == TokenType.VALUE) {
                double val = -Double.parseDouble(expression.get(i + 1).expression());
                fixed.add(new ScannedToken(String.valueOf(val), TokenType.VALUE));
                i += 2;  // Skip the - and number.
            } else {
                fixed.add(expression.get(i));
                i++;
            }
        }
        return fixed;
    }
}

// The main plugin class—handles startup and shutdown.
public class ExcreleCalc extends JavaPlugin {
    @Override
    public void onEnable() {
        // Plugin starts! Hook up the /calc command.
        getCommand("calc").setExecutor(new CalcCommand(this));
        getLogger().info("ExcreleCalc loaded! Math adventures await. 🚀");
    }

    @Override
    public void onDisable() {
        getLogger().info("ExcreleCalc says bye—hope you crunched some numbers!");
    }
}

// The command handler: What happens when a player types /calc.
class CalcCommand implements CommandExecutor {
    private final ExcreleCalc plugin;

    public CalcCommand(ExcreleCalc plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ChatColor.RED + "Usage: /calc <expression>");
            sender.sendMessage(ChatColor.YELLOW + "Try: /calc 2+3, /calc sqrt(25), /calc (4*2)^2 - 3.5");
            return true;
        }

        String expr = String.join(" ", args);  // Glue args back: "/calc 2 + 2" -> "2 + 2".

        try {
            Scanner scanner = new Scanner(expr);
            List<ScannedToken> tokens = scanner.scan();
            Parser parser = new Parser(tokens);
            List<ScannedToken> parsed = parser.parse();
            double result = scanner.evaluate(parsed);
            sender.sendMessage(ChatColor.GREEN + "Result: " + result);  // Green victory text!
        } catch (ArithmeticException e) {
            sender.sendMessage(ChatColor.RED + "Math error: " + e.getMessage());
        } catch (Exception e) {
            sender.sendMessage(ChatColor.RED + "Oops! Bad expression: " + e.getMessage() + " Check spelling.");
        }
        return true;
    }
}