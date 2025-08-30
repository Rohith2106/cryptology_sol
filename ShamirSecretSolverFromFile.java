import org.json.JSONObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.math.BigInteger;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Recovers a secret from a set of shares provided in a JSON file.
 * The file path is passed as a command-line argument.
 */
public class ShamirSecretSolverFromFile {

    // A record to hold a share (a point on the polynomial).
    public record Point(int x, BigInteger y) {}

    // A class for high-precision fraction arithmetic using BigInteger.
    public static class Fraction {
        private final BigInteger numerator;
        private final BigInteger denominator;

        public Fraction(BigInteger num) {
            this.numerator = num;
            this.denominator = BigInteger.ONE;
        }

        public Fraction(BigInteger num, BigInteger den) {
            if (den.equals(BigInteger.ZERO)) {
                throw new IllegalArgumentException("Denominator cannot be zero.");
            }
            BigInteger commonDivisor = num.gcd(den);
            this.numerator = num.divide(commonDivisor);
            this.denominator = den.divide(commonDivisor);
        }

        public Fraction add(Fraction other) {
            BigInteger newNumerator = this.numerator.multiply(other.denominator)
                    .add(other.numerator.multiply(this.denominator));
            BigInteger newDenominator = this.denominator.multiply(other.denominator);
            return new Fraction(newNumerator, newDenominator);
        }

        public Fraction multiply(BigInteger value) {
            return new Fraction(this.numerator.multiply(value), this.denominator);
        }

        public BigInteger bigIntegerValue() {
            return this.numerator.divide(this.denominator);
        }
    }

    // A utility to generate combinations.
    public static class CombinationGenerator {
        public static <T> List<List<T>> generate(List<T> elements, int k) {
            List<List<T>> allCombinations = new ArrayList<>();
            generateRecursive(elements, k, 0, new ArrayList<>(), allCombinations);
            return allCombinations;
        }

        private static <T> void generateRecursive(List<T> elements, int k, int start, List<T> current, List<List<T>> all) {
            if (current.size() == k) {
                all.add(new ArrayList<>(current));
                return;
            }
            for (int i = start; i < elements.size(); i++) {
                current.add(elements.get(i));
                generateRecursive(elements, k, i + 1, current, all);
                current.remove(current.size() - 1); // backtrack
            }
        }
    }

    public static void main(String[] args) {
        // 1. Check for command-line argument and read the file
        if (args.length == 0) {
            System.err.println("Error: Please provide the path to the JSON input file.");
            System.err.println("Usage: java ShamirSecretSolver <path_to_file.json>");
            return;
        }

        try {
            String jsonInput = new String(Files.readAllBytes(Paths.get(args[0])));
            JSONObject data = new JSONObject(jsonInput);

            // 2. Parse keys and points from JSON
            int k = data.getJSONObject("keys").getInt("k");
            List<Point> points = new ArrayList<>();
            for (String key : data.keySet()) {
                if ("keys".equals(key)) continue;

                int x = Integer.parseInt(key);
                JSONObject pointData = data.getJSONObject(key);
                int base = Integer.parseInt(pointData.getString("base"));
                String valueStr = pointData.getString("value");
                BigInteger y = new BigInteger(valueStr.toLowerCase(), base);
                points.add(new Point(x, y));
            }

            // 3. Generate all combinations of k points
            List<List<Point>> combinations = CombinationGenerator.generate(points, k);
            List<BigInteger> secrets = new ArrayList<>();

            // 4. For each combination, calculate the secret using Lagrange Interpolation
            for (List<Point> comb : combinations) {
                Fraction p0 = new Fraction(BigInteger.ZERO); // y-intercept P(0)
                for (int i = 0; i < comb.size(); i++) {
                    Point currentPoint = comb.get(i);
                    BigInteger xi = BigInteger.valueOf(currentPoint.x());
                    BigInteger yi = currentPoint.y();
                    BigInteger num = BigInteger.ONE;
                    BigInteger den = BigInteger.ONE;

                    for (int j = 0; j < comb.size(); j++) {
                        if (i == j) continue;
                        BigInteger xj = BigInteger.valueOf(comb.get(j).x());
                        num = num.multiply(xj.negate());
                        den = den.multiply(xi.subtract(xj));
                    }
                    Fraction term = new Fraction(num, den).multiply(yi);
                    p0 = p0.add(term);
                }
                secrets.add(p0.bigIntegerValue());
            }

            // 5. Find the most common secret
            Map<BigInteger, Long> counts = secrets.stream()
                    .collect(Collectors.groupingBy(s -> s, Collectors.counting()));
            BigInteger secret = Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey();

            // 6. Identify the invalid share
            Set<Integer> correctXs = new HashSet<>();
            for (int i = 0; i < combinations.size(); i++) {
                if (secrets.get(i).equals(secret)) {
                    combinations.get(i).forEach(p -> correctXs.add(p.x()));
                }
            }

            Integer invalidX = null;
            BigInteger invalidY = null;
            for (Point p : points) {
                if (!correctXs.contains(p.x())) {
                    invalidX = p.x();
                    invalidY = p.y();
                    break;
                }
            }

            // 7. Print the final results
            System.out.println("secret : " + secret);
            if (invalidX != null) {
                System.out.println("invalid key: " + invalidX);
                System.out.println("invalid key value: " + invalidY);
            } else {
                System.out.println("invalid key: None");
                System.out.println("invalid key value: None");
            }

        } catch (IOException e) {
            System.err.println("Error reading file: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("An unexpected error occurred: " + e.getMessage());
            e.printStackTrace();
        }
    }
}