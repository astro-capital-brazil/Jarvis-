package com.example.data

import java.util.Locale
import kotlin.math.*

data class CalculationResult(
    val title: String,
    val formulaUsed: String,
    val inputSummary: String,
    val outputValue: String,
    val stepByStepExplanation: List<String>,
    val graphFunctionType: String? = null,
    val plotPoints: List<Pair<Float, Float>> = emptyList()
)

object JarvisMathEngine {

    fun evaluateQuery(query: String): CalculationResult? {
        val lower = query.lowercase().trim()
        return when {
            lower.contains("cylinder") && lower.contains("volume") -> solveCylinderVolume(lower)
            lower.contains("sphere") && lower.contains("volume") -> solveSphereVolume(lower)
            lower.contains("circle") && lower.contains("area") -> solveCircleArea(lower)
            lower.contains("carnot") || lower.contains("efficiency") -> solveCarnotCycle(lower)
            lower.contains("reynolds") || lower.contains("pipe") || lower.contains("fluid") -> solveReynoldsNumber(lower)
            lower.contains("quadratic") || lower.contains("roots") || lower.contains("solve x^2") || lower.contains("ax^2") -> solveQuadraticEquation(lower)
            lower.contains("ideal gas") || lower.contains("pv=nrt") || lower.contains("pressure") -> solveIdealGas(lower)
            lower.contains("integral") || lower.contains("integrate") -> solveDefiniteIntegral(lower)
            lower.contains("derivative") || lower.contains("differentiate") -> solveNumericalDerivative(lower)
            lower.contains("graph") || lower.contains("plot") || lower.contains("sine") || lower.contains("curve") -> generateGraphData(lower)
            else -> null
        }
    }

    private fun solveCarnotCycle(query: String): CalculationResult {
        val th = extractNumber(query, "th", 600.0)
        val tc = extractNumber(query, "tc", 300.0)
        val eta = 1.0 - (tc / th)
        val percentage = (eta * 100.0).roundToInt()

        val steps = listOf(
            "Step 1: Identify given temperatures (Hot reservoir Th = $th K, Cold reservoir Tc = $tc K).",
            "Step 2: State Carnot efficiency governing equation: η = 1 - (Tc / Th).",
            "Step 3: Substitute absolute temperatures: η = 1 - ($tc / $th) = 1 - ${String.format(Locale.US, "%.3f", tc/th)}.",
            "Step 4: Compute final efficiency: η = ${String.format(Locale.US, "%.4f", eta)} ($percentage%).",
            "Physical Meaning: Maximum theoretical thermal efficiency possible for a heat engine operating between these two thermal reservoirs."
        )

        val points = (0..20).map { i ->
            val x = i.toFloat() / 20f
            Pair(x, (1f - (tc.toFloat() / (th.toFloat() * (1f + x * 0.5f)))) * 100f)
        }

        return CalculationResult(
            title = "Carnot Heat Engine Efficiency",
            formulaUsed = "η = 1 - (Tc / Th)",
            inputSummary = "Th = $th K, Tc = $tc K",
            outputValue = "$percentage% (${String.format(Locale.US, "%.4f", eta)})",
            stepByStepExplanation = steps,
            graphFunctionType = "exponential",
            plotPoints = points
        )
    }

    private fun solveReynoldsNumber(query: String): CalculationResult {
        val rho = extractNumber(query, "density", 998.0)
        val v = extractNumber(query, "velocity", 2.0)
        val d = extractNumber(query, "diameter", 0.05)
        val mu = extractNumber(query, "viscosity", 0.001)

        val re = (rho * v * d) / mu
        val flowRegime = when {
            re < 2300 -> "Laminar Flow (Re < 2,300)"
            re in 2300.0..4000.0 -> "Transition Flow (2,300 ≤ Re ≤ 4,000)"
            else -> "Turbulent Flow (Re > 4,000)"
        }

        val steps = listOf(
            "Step 1: Identify fluid properties (Density ρ = $rho kg/m³, Velocity v = $v m/s, Diameter D = $d m, Dynamic Viscosity μ = $mu Pa·s).",
            "Step 2: State Reynolds number governing formula: Re = (ρ * v * D) / μ.",
            "Step 3: Substitute values: Re = ($rho * $v * $d) / $mu.",
            "Step 4: Compute Reynolds Number: Re = ${String.format(Locale.US, "%.1f", re)}.",
            "Conclusion: $flowRegime."
        )

        return CalculationResult(
            title = "Fluid Mechanics Reynolds Number",
            formulaUsed = "Re = (ρ * v * D) / μ",
            inputSummary = "ρ = $rho, v = $v, D = $d, μ = $mu",
            outputValue = "${String.format(Locale.US, "%.1f", re)} — $flowRegime",
            stepByStepExplanation = steps
        )
    }

    private fun solveQuadraticEquation(query: String): CalculationResult {
        val a = extractCoefficient(query, 'a', 1.0)
        val b = extractCoefficient(query, 'b', -5.0)
        val c = extractCoefficient(query, 'c', 6.0)

        val discriminant = (b * b) - (4.0 * a * c)
        val steps = mutableListOf<String>()
        steps.add("Step 1: Identify quadratic coefficients (a = $a, b = $b, c = $c for ax² + bx + c = 0).")
        steps.add("Step 2: Compute discriminant Δ = b² - 4ac = ($b)² - (4 * $a * $c) = $discriminant.")

        val output = if (discriminant > 0) {
            val root1 = (-b + sqrt(discriminant)) / (2.0 * a)
            val root2 = (-b - sqrt(discriminant)) / (2.0 * a)
            steps.add("Step 3: Two distinct real roots: x = (-b ± √Δ) / 2a.")
            steps.add("Root 1 = ${String.format(Locale.US, "%.3f", root1)}, Root 2 = ${String.format(Locale.US, "%.3f", root2)}")
            "x₁ = ${String.format(Locale.US, "%.3f", root1)}, x₂ = ${String.format(Locale.US, "%.3f", root2)}"
        } else if (abs(discriminant) < 1e-5) {
            val root = -b / (2.0 * a)
            steps.add("Step 3: Discriminant is zero; single repeated root: x = -b / 2a = $root.")
            "x = ${String.format(Locale.US, "%.3f", root)}"
        } else {
            val realPart = -b / (2.0 * a)
            val imagPart = sqrt(-discriminant) / (2.0 * a)
            steps.add("Step 3: Complex conjugate roots: x = $realPart ± ${String.format(Locale.US, "%.3f", imagPart)}i.")
            "x = $realPart ± ${String.format(Locale.US, "%.3f", imagPart)}i"
        }

        val points = (-10..10).map { i ->
            val x = i.toFloat()
            Pair(x, (a * x * x + b * x + c).toFloat())
        }

        return CalculationResult(
            title = "Quadratic Equation Solver (${a}x² + ${b}x + $c = 0)",
            formulaUsed = "x = (-b ± √(b² - 4ac)) / 2a",
            inputSummary = "a = $a, b = $b, c = $c",
            outputValue = output,
            stepByStepExplanation = steps,
            graphFunctionType = "quadratic",
            plotPoints = points
        )
    }

    private fun solveIdealGas(query: String): CalculationResult {
        val p = 101325.0
        val v = 0.0224
        val t = 273.15
        val r = 8.314
        val n = (p * v) / (r * t)

        val steps = listOf(
            "Step 1: State Ideal Gas Law: P * V = n * R * T.",
            "Step 2: Given Pressure P = $p Pa, Volume V = $v m³, Temperature T = $t K, Universal Gas Constant R = $r J/(mol·K).",
            "Step 3: Solve for moles n = (P * V) / (R * T) = ($p * $v) / ($r * $t).",
            "Step 4: Computed Moles n = ${String.format(Locale.US, "%.4f", n)} moles."
        )

        return CalculationResult(
            title = "Ideal Gas Law Computation",
            formulaUsed = "PV = nRT",
            inputSummary = "P = $p Pa, V = $v m³, T = $t K",
            outputValue = "n = ${String.format(Locale.US, "%.4f", n)} moles",
            stepByStepExplanation = steps
        )
    }

    private fun solveDefiniteIntegral(query: String): CalculationResult {
        val a = 0.0
        val b = 3.0
        val n = 100
        val h = (b - a) / n
        var sum = 0.0
        for (i in 0..n) {
            val x = a + i * h
            val fx = x * x
            sum += when (i) {
                0, n -> fx
                else -> if (i % 2 == 1) 4 * fx else 2 * fx
            }
        }
        val integral = (h / 3.0) * sum
        val steps = listOf(
            "Step 1: Evaluate definite integral ∫₀³ x² dx using numerical Simpson's rule (n = 100 partitions).",
            "Step 2: Analytical antiderivative: [x³ / 3] from 0 to 3 = (3³ / 3) - (0³ / 3) = 27 / 3 = 9.0.",
            "Step 3: Numerical approximation result: ${String.format(Locale.US, "%.4f", integral)}."
        )
        val points = (0..20).map { i ->
            val x = (i * 3f) / 20f
            Pair(x, x * x)
        }
        return CalculationResult(
            title = "Definite Integral ∫ x² dx",
            formulaUsed = "∫ x² dx = [x³ / 3] + C",
            inputSummary = "Lower limit a = 0, Upper limit b = 3",
            outputValue = String.format(Locale.US, "%.4f", integral),
            stepByStepExplanation = steps,
            graphFunctionType = "quadratic",
            plotPoints = points
        )
    }

    private fun solveNumericalDerivative(query: String): CalculationResult {
        val x0 = 2.0
        val dx = 1e-5
        val fx1 = (x0 + dx).let { it * it * it }
        val fx0 = (x0 - dx).let { it * it * it }
        val derivative = (fx1 - fx0) / (2.0 * dx)

        val steps = listOf(
            "Step 1: Find derivative of f(x) = x³ at x = 2 using central difference formula f'(x) ≈ [f(x+dx) - f(x-dx)] / 2dx.",
            "Step 2: Analytical derivative: f'(x) = 3x² -> f'(2) = 3(2)² = 12.0.",
            "Step 3: Computed numerical derivative: ${String.format(Locale.US, "%.3f", derivative)}."
        )
        val points = (-10..10).map { i ->
            val x = i.toFloat() / 5f
            Pair(x, x * x * x)
        }
        return CalculationResult(
            title = "Numerical Derivative d/dx (x³ at x = 2)",
            formulaUsed = "f'(x) = 3x²",
            inputSummary = "Function f(x) = x³, Point x = 2",
            outputValue = String.format(Locale.US, "%.3f", derivative),
            stepByStepExplanation = steps,
            graphFunctionType = "cubic",
            plotPoints = points
        )
    }

    private fun generateGraphData(query: String): CalculationResult {
        val points = (-20..20).map { i ->
            val x = i.toFloat() / 4f
            Pair(x, sin(x) * exp(-0.1f * abs(x)))
        }
        val steps = listOf(
            "Step 1: Function selected: f(x) = sin(x) * e^(-0.1|x|).",
            "Step 2: Generated coordinate array across range [-5.0, 5.0] with step 0.25.",
            "Step 3: Plotted interactive 2D graph with grid lines and coordinates."
        )
        return CalculationResult(
            title = "Interactive Function Visualization: f(x) = sin(x) * e^(-0.1|x|)",
            formulaUsed = "y = sin(x) * e^(-0.1|x|)",
            inputSummary = "Domain: x ∈ [-5, 5]",
            outputValue = "Generated 41 coordinate data points",
            stepByStepExplanation = steps,
            graphFunctionType = "sine",
            plotPoints = points
        )
    }

    private fun solveCylinderVolume(query: String): CalculationResult {
        val r = extractAnyNumber(query, listOf("radius", "rad", "r"), 3.0)
        val h = extractAnyNumber(query, listOf("height", "ht", "h"), 5.0)
        val volume = PI * r * r * h
        val surfaceArea = 2.0 * PI * r * (r + h)

        val steps = listOf(
            "Step 1: Identify cylinder dimensions: radius r = $r, height h = $h.",
            "Step 2: Apply the cylinder volume formula: V = π · r² · h.",
            "Step 3: Substitute values: V = π · ($r)² · $h = ${String.format(Locale.US, "%.4f", r * r * h)}π.",
            "Step 4: Compute volume: V ≈ ${String.format(Locale.US, "%.2f", volume)} cubic units (Total surface area ≈ ${String.format(Locale.US, "%.2f", surfaceArea)} sq units)."
        )

        return CalculationResult(
            title = "Cylinder Volume & Surface Area",
            formulaUsed = "V = π · r² · h",
            inputSummary = "r = $r, h = $h",
            outputValue = "${String.format(Locale.US, "%.2f", volume)} cubic units",
            stepByStepExplanation = steps
        )
    }

    private fun solveSphereVolume(query: String): CalculationResult {
        val r = extractAnyNumber(query, listOf("radius", "rad", "r"), 3.0)
        val volume = (4.0 / 3.0) * PI * r * r * r
        val steps = listOf(
            "Step 1: Identify sphere radius r = $r.",
            "Step 2: Apply the sphere volume formula: V = (4/3) · π · r³.",
            "Step 3: Compute volume: V ≈ ${String.format(Locale.US, "%.2f", volume)} cubic units."
        )
        return CalculationResult(
            title = "Sphere Volume",
            formulaUsed = "V = (4/3) · π · r³",
            inputSummary = "r = $r",
            outputValue = "${String.format(Locale.US, "%.2f", volume)} cubic units",
            stepByStepExplanation = steps
        )
    }

    private fun solveCircleArea(query: String): CalculationResult {
        val r = extractAnyNumber(query, listOf("radius", "rad", "r"), 3.0)
        val area = PI * r * r
        val circumference = 2.0 * PI * r
        val steps = listOf(
            "Step 1: Identify circle radius r = $r.",
            "Step 2: Apply circle area formula: A = π · r².",
            "Step 3: Compute area: A ≈ ${String.format(Locale.US, "%.2f", area)} sq units (Circumference C ≈ ${String.format(Locale.US, "%.2f", circumference)})."
        )
        return CalculationResult(
            title = "Circle Area & Circumference",
            formulaUsed = "A = π · r²",
            inputSummary = "r = $r",
            outputValue = "${String.format(Locale.US, "%.2f", area)} sq units",
            stepByStepExplanation = steps
        )
    }

    private fun extractAnyNumber(query: String, keys: List<String>, defaultVal: Double): Double {
        for (key in keys) {
            val regex = Regex("\\b${Regex.escape(key)}\\s*(?:[=:]|\\s)\\s*([+-]?\\d*\\.?\\d+)", RegexOption.IGNORE_CASE)
            val match = regex.find(query)
            val parsed = match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (parsed != null) return parsed
        }
        return defaultVal
    }

    private fun extractNumber(query: String, key: String, defaultVal: Double): Double {
        val regex = Regex("\\b${Regex.escape(key)}\\s*(?:[=:]|\\s)\\s*([+-]?\\d*\\.?\\d+)", RegexOption.IGNORE_CASE)
        val match = regex.find(query)
        if (match != null) {
            match.groupValues.getOrNull(1)?.toDoubleOrNull()?.let { return it }
        }
        return defaultVal
    }

    private fun extractCoefficient(query: String, target: Char, defaultVal: Double): Double {
        val regex = Regex("([+-]?\\d*\\.?\\d*)\\s*\\*?\\s*${target}(?:\\^2|²)?", RegexOption.IGNORE_CASE)
        val match = regex.find(query)
        if (match != null) {
            val raw = match.groupValues.getOrNull(1)?.trim().orEmpty()
            when (raw) {
                "" -> return 1.0
                "+" -> return 1.0
                "-" -> return -1.0
                else -> raw.toDoubleOrNull()?.let { return it }
            }
        }
        return defaultVal
    }
}
