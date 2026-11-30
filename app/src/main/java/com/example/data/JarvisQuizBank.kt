package com.example.data

import com.example.model.QuizQuestion

object JarvisQuizBank {

    fun getQuestionsForCourse(
        courseCode: String,
        questionCount: Int = 10
    ): Pair<String, List<QuizQuestion>> {
        val targetCount = questionCount.coerceIn(5, 30)
        val (topic, baseList) = when (courseCode.uppercase().trim()) {
            "MEE 201" -> "Thermodynamics (200L Mech Eng)" to mee201ThermodynamicsQuestions()
            "MEE 202" -> "Fluid Mechanics (200L Mech Eng)" to mee202FluidMechanicsQuestions()
            "MEE 203" -> "Strength of Materials (200L Mech Eng)" to mee203StrengthQuestions()
            "MTH" -> "Engineering Calculus & Matrices" to mthQuizQuestions()
            "PHY 202" -> "Kirchhoff's Laws & Circuits" to phyQuizQuestions()
            "CHM" -> "Equilibrium & Electrochemistry" to chmQuizQuestions()
            "BIO" -> "Cell Biology & Genetics" to bioQuizQuestions()
            "GST" -> "Academic Writing & Logic" to gstQuizQuestions()
            else -> "Thermodynamics (200L Mech Eng)" to mee201ThermodynamicsQuestions()
        }

        val combined = buildExpandedPool(courseCode.uppercase().trim(), baseList, targetCount)
        return topic to combined.take(targetCount)
    }

    fun buildStudyPlan(courseCode: String, daysUntilExam: Int = 7): String {
        val days = daysUntilExam.coerceIn(1, 30)
        return when {
            days >= 7 -> "Study Plan ($days days left for $courseCode): Days 1-2 read Chapters 1 & 2 + core definitions; Days 3-4 work derivations & problem sets; Days 5-6 solve MAU past questions under timed CBT; Day 7 quick formula revision & rest."
            days >= 3 -> "Crash Plan ($days days left for $courseCode): Today master Chapters 1 & 2 + key formulas; Tomorrow solve 20 CBT questions & past papers; Final day review mistakes."
            else -> "Final Sprint ($days day(s) left for $courseCode): Focus on high-yield past question patterns, units/conversions, and run a 20-question mock CBT now."
        }
    }

    private fun buildExpandedPool(
        courseCode: String,
        baseList: List<QuizQuestion>,
        targetCount: Int
    ): List<QuizQuestion> {
        val generated = generateEngineeringVariations(courseCode)
        val master = (baseList + generated + crossCourseDrills(courseCode)).distinctBy { it.question }
        return if (master.size >= targetCount) {
            master.take(targetCount)
        } else {
            val out = master.toMutableList()
            var cycle = 1
            while (out.size < targetCount && master.isNotEmpty()) {
                val src = master[out.size % master.size]
                out.add(src.copy(question = "[MAU Past Set #$cycle] ${src.question}"))
                cycle++
            }
            out
        }
    }

    private fun generateEngineeringVariations(courseCode: String): List<QuizQuestion> {
        val out = mutableListOf<QuizQuestion>()
        when (courseCode) {
            "MEE 201" -> {
                val temps = listOf(400 to 200, 800 to 400, 1000 to 250, 900 to 300, 500 to 300)
                temps.forEachIndexed { idx, (th, tl) ->
                    val eff = ((1.0 - tl.toDouble() / th) * 100.0).toInt()
                    out.add(
                        QuizQuestion(
                            id = "mee201_gen_$idx",
                            courseCode = "MEE 201",
                            question = "A Carnot engine operates between T_H = $th K and T_L = $tl K. Calculate its maximum thermal efficiency:",
                            options = listOf("${(eff - 15).coerceAtLeast(5)}%", "$eff%", "${(eff + 10).coerceAtMost(99)}%", "${(100 - eff)}%"),
                            correctIndex = 1,
                            explanation = "eta_Carnot = 1 - T_L/T_H = 1 - ($tl/$th) = $eff%."
                        )
                    )
                }
                val heats = listOf(120 to 45, 200 to 80, 150 to 50, 95 to 35, 300 to 110)
                heats.forEachIndexed { idx, (q, w) ->
                    val du = q - w
                    out.add(
                        QuizQuestion(
                            id = "mee201_first_$idx",
                            courseCode = "MEE 201",
                            question = "During a process, $q kJ of heat is supplied to a closed system while it performs $w kJ of work. Find delta U:",
                            options = listOf("${du - 10} kJ", "$du kJ", "${q + w} kJ", "${w - q} kJ"),
                            correctIndex = 1,
                            explanation = "First Law: delta U = Q - W = $q - $w = $du kJ."
                        )
                    )
                }
            }
            "MEE 202" -> {
                val depths = listOf(2, 4, 8, 10, 12, 15)
                depths.forEachIndexed { idx, h ->
                    val pKpa = String.format(java.util.Locale.US, "%.2f", (1000 * 9.81 * h) / 1000.0)
                    out.add(
                        QuizQuestion(
                            id = "mee202_gen_$idx",
                            courseCode = "MEE 202",
                            question = "Compute hydrostatic gauge pressure at depth $h m in freshwater (rho = 1000 kg/m^3, g = 9.81 m/s^2):",
                            options = listOf("$pKpa kPa", "${h * 100} kPa", "${h * 2} kPa", "${h * 49} kPa"),
                            correctIndex = 0,
                            explanation = "P = rho*g*h = 1000*9.81*$h = $pKpa kPa."
                        )
                    )
                }
            }
            "MEE 203" -> {
                val loads = listOf(20 to 100, 50 to 250, 60 to 200, 90 to 300, 100 to 500)
                loads.forEachIndexed { idx, (fKn, areaMm2) ->
                    val stress = (fKn * 1000) / areaMm2
                    out.add(
                        QuizQuestion(
                            id = "mee203_gen_$idx",
                            courseCode = "MEE 203",
                            question = "A bar with cross-sectional area $areaMm2 mm^2 carries axial load $fKn kN. Find normal stress:",
                            options = listOf("${stress / 2} MPa", "$stress MPa", "${stress * 2} MPa", "${fKn} MPa"),
                            correctIndex = 1,
                            explanation = "sigma = F/A = ${fKn * 1000} N / $areaMm2 mm^2 = $stress MPa."
                        )
                    )
                }
            }
            else -> {
                val nums = listOf(2, 4, 5, 6, 7)
                nums.forEachIndexed { idx, k ->
                    out.add(
                        QuizQuestion(
                            id = "${courseCode}_gen_$idx",
                            courseCode = courseCode,
                            question = "Evaluate limit as x -> 0 of sin(${k}x) / x:",
                            options = listOf("0", "1", "$k", "${k * 2}"),
                            correctIndex = 2,
                            explanation = "Standard limit: lim_{x->0} sin(${k}x)/x = $k."
                        )
                    )
                }
            }
        }
        return out
    }

    private fun crossCourseDrills(primaryCourse: String): List<QuizQuestion> = when {
        primaryCourse.startsWith("MEE") ->
            (mee201ThermodynamicsQuestions() + mee202FluidMechanicsQuestions() + mee203StrengthQuestions() + mthQuizQuestions())
        else ->
            (mthQuizQuestions() + phyQuizQuestions() + gstQuizQuestions() + chmQuizQuestions() + bioQuizQuestions())
    }

    private fun mee201ThermodynamicsQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "MEE 201",
            question = "According to the First Law of Thermodynamics for a closed system undergoing a process, the net energy transfer is given by:",
            options = listOf("Q - W = delta U", "Q + W = delta S", "P * V = m * R * T", "W = delta H / T"),
            correctIndex = 0,
            explanation = "For a closed stationary system, the First Law states that heat added minus work done by the system equals the change in internal energy: Q - W = delta U."
        ),
        QuizQuestion(
            courseCode = "MEE 201",
            question = "What is the maximum theoretical thermal efficiency of a Carnot heat engine operating between reservoirs at 600 K and 300 K?",
            options = listOf("25%", "50%", "66.7%", "75%"),
            correctIndex = 1,
            explanation = "Carnot efficiency eta = 1 - (T_L / T_H) = 1 - (300 / 600) = 1 - 0.5 = 0.50 (50%). Always use Kelvin temperatures."
        ),
        QuizQuestion(
            courseCode = "MEE 201",
            question = "During a reversible adiabatic (isentropic) expansion of an ideal gas, which property remains constant?",
            options = listOf("Temperature", "Pressure", "Specific Entropy (s)", "Internal Energy"),
            correctIndex = 2,
            explanation = "An isentropic process is both adiabatic (Q = 0) and internally reversible, meaning delta S = 0 so specific entropy stays constant."
        ),
        QuizQuestion(
            courseCode = "MEE 201",
            question = "Specific enthalpy (h) is mathematically defined in terms of internal energy (u), pressure (P), and specific volume (v) as:",
            options = listOf("h = u - Pv", "h = u + Pv", "h = u * Pv", "h = Ts - Pv"),
            correctIndex = 1,
            explanation = "Enthalpy combines internal energy and flow work: h = u + Pv (kJ/kg)."
        ),
        QuizQuestion(
            courseCode = "MEE 201",
            question = "In a steady-flow nozzle used in Mechanical Engineering turbines, the primary energy conversion is:",
            options = listOf(
                "Kinetic energy to shaft work",
                "Enthalpy into kinetic energy",
                "Chemical energy into potential energy",
                "Work into heat rejection"
            ),
            correctIndex = 1,
            explanation = "A nozzle accelerates a fluid by converting high inlet enthalpy (pressure/thermal energy) into high outlet kinetic energy (delta(V^2/2) = -delta h)."
        )
    )

    private fun mee202FluidMechanicsQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "MEE 202",
            question = "Bernoulli's equation assumes the fluid flow is steady, incompressible, frictionless (inviscid), and evaluated:",
            options = listOf("Across a shock wave", "Along a streamline", "Only in turbulent pipes", "With zero gravity"),
            correctIndex = 1,
            explanation = "Standard Bernoulli equation (P/rho*g + V^2/2g + z = constant) applies along a streamline under steady, incompressible, inviscid assumptions."
        ),
        QuizQuestion(
            courseCode = "MEE 202",
            question = "For internal flow inside a circular pipe, the flow is generally considered laminar when the Reynolds number Re is:",
            options = listOf("Re < 2300", "2300 < Re < 4000", "Re > 4000", "Re > 10000"),
            correctIndex = 0,
            explanation = "In circular pipes, laminar flow persists up to Reynolds number Re = (rho*V*D)/mu <= 2300."
        ),
        QuizQuestion(
            courseCode = "MEE 202",
            question = "Hydrostatic gauge pressure at a depth h = 5 m in water (rho = 1000 kg/m^3, g = 9.81 m/s^2) is:",
            options = listOf("4.905 kPa", "49.05 kPa", "98.1 kPa", "490.5 kPa"),
            correctIndex = 1,
            explanation = "P_gauge = rho * g * h = 1000 * 9.81 * 5 = 49,050 Pa = 49.05 kPa."
        ),
        QuizQuestion(
            courseCode = "MEE 202",
            question = "The continuity equation for steady incompressible fluid flow between section 1 and section 2 states:",
            options = listOf("P1*A1 = P2*A2", "A1*V1 = A2*V2", "V1/A1 = V2/A2", "rho1*P1 = rho2*P2"),
            correctIndex = 1,
            explanation = "For constant density rho, conservation of mass simplifies to constant volumetric flow rate: Q = A1*V1 = A2*V2."
        ),
        QuizQuestion(
            courseCode = "MEE 202",
            question = "Dynamic viscosity (mu) of a Newtonian fluid relates shear stress (tau) to velocity gradient (du/dy) via:",
            options = listOf("tau = mu * (du/dy)", "tau = (du/dy) / mu", "tau = mu * u^2", "tau = rho * mu"),
            correctIndex = 0,
            explanation = "Newton's Law of Viscosity states tau = mu * (du/dy), where mu has SI units Pa·s or N·s/m^2."
        )
    )

    private fun mee203StrengthQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "MEE 203",
            question = "Within the linear elastic region of a material, Hooke's Law states that normal stress (sigma) equals:",
            options = listOf("E / epsilon", "E * epsilon", "G * epsilon^2", "F * L"),
            correctIndex = 1,
            explanation = "Hooke's Law: sigma = E * epsilon, where E is Young's Modulus of Elasticity and epsilon is axial strain."
        ),
        QuizQuestion(
            courseCode = "MEE 203",
            question = "A steel rod of cross-sectional area 200 mm^2 carries an axial tensile load of 40 kN. What is the axial stress?",
            options = listOf("20 MPa", "80 MPa", "200 MPa", "400 MPa"),
            correctIndex = 2,
            explanation = "sigma = F / A = 40,000 N / 200 mm^2 = 200 N/mm^2 = 200 MPa."
        ),
        QuizQuestion(
            courseCode = "MEE 203",
            question = "At a point along a beam where the shear force diagram crosses zero (V = 0), the bending moment is typically:",
            options = listOf("Zero", "Infinite", "A local maximum or minimum", "Equal to the support reaction"),
            correctIndex = 2,
            explanation = "Since dM/dx = V, whenever shear force V = 0, the slope of the bending moment diagram is zero, locating a peak (maximum or minimum) moment."
        ),
        QuizQuestion(
            courseCode = "MEE 203",
            question = "In the torsion formula for a circular shaft (tau / r = T / J = G * theta / L), what does J represent?",
            options = listOf("Young's modulus", "Polar moment of inertia", "Shear modulus", "Bending stress"),
            correctIndex = 1,
            explanation = "J is the polar second moment of area (pi * d^4 / 32 for a solid circular shaft)."
        ),
        QuizQuestion(
            courseCode = "MEE 203",
            question = "Poisson's ratio (nu) is defined as the negative ratio of:",
            options = listOf(
                "Axial stress to shear stress",
                "Lateral strain to axial strain",
                "Axial strain to lateral strain",
                "Yield strength to ultimate strength"
            ),
            correctIndex = 1,
            explanation = "nu = - (epsilon_lateral / epsilon_axial). For most metals, Poisson's ratio lies around 0.25 to 0.35."
        )
    )

    private fun phyQuizQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "PHY 202",
            question = "Kirchhoff's Current Law (KCL) at any electrical node is a direct consequence of which conservation law?",
            options = listOf("Conservation of Energy", "Conservation of Electric Charge", "Conservation of Linear Momentum", "Conservation of Magnetic Flux"),
            correctIndex = 1,
            explanation = "Kirchhoff's Current Law states that the algebraic sum of currents entering a junction is zero (Sigma I = 0), expressing conservation of electric charge."
        ),
        QuizQuestion(
            courseCode = "PHY 202",
            question = "In a series RLC circuit operating at its resonant frequency, what is the net circuit impedance Z?",
            options = listOf("Purely reactive (Z = j*omega*L)", "Minimum and purely resistive (Z = R)", "Zero ohms", "Infinite impedance"),
            correctIndex = 1,
            explanation = "At resonance, X_L = X_C. They cancel in series, leaving minimum impedance Z = R."
        ),
        QuizQuestion(
            courseCode = "PHY 202",
            question = "According to Faraday's law of electromagnetic induction, induced EMF is proportional to:",
            options = listOf("Time rate of change of magnetic flux (dPhi/dt)", "Electrostatic resistance", "Squared electric field", "Static magnetic moment"),
            correctIndex = 0,
            explanation = "Faraday's Law states EMF = -N*(dPhi/dt)."
        ),
        QuizQuestion(
            courseCode = "PHY 202",
            question = "Two resistors of 6 ohms and 3 ohms are connected in parallel across a 12V DC source. What is total current supplied?",
            options = listOf("2 A", "4 A", "6 A", "18 A"),
            correctIndex = 2,
            explanation = "R_eq = (6*3)/(6+3) = 2 ohms. I = 12V / 2 ohms = 6 A."
        ),
        QuizQuestion(
            courseCode = "PHY 202",
            question = "In an AC electrical power system, what is the power factor when voltage and current are completely in phase?",
            options = listOf("0.0", "0.5 lagging", "0.707 leading", "1.0 (Unity)"),
            correctIndex = 3,
            explanation = "Power factor = cos(theta). When theta = 0, cos(0) = 1.0."
        )
    )

    private fun mthQuizQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "MTH",
            question = "What is the derivative of f(x) = x * ln(x) with respect to x?",
            options = listOf("1 / x", "ln(x) + 1", "x / ln(x)", "ln(x) - 1"),
            correctIndex = 1,
            explanation = "Product rule: d/dx[x]*ln(x) + x*d/dx[ln(x)] = ln(x) + 1."
        ),
        QuizQuestion(
            courseCode = "MTH",
            question = "Evaluate the definite integral of 2x dx from x = 1 to x = 3.",
            options = listOf("4", "8", "9", "12"),
            correctIndex = 1,
            explanation = "[x^2]_1^3 = 9 - 1 = 8."
        ),
        QuizQuestion(
            courseCode = "MTH",
            question = "What is the limit of sin(3x) / x as x approaches 0?",
            options = listOf("0", "1", "3", "Does not exist"),
            correctIndex = 2,
            explanation = "3 * lim_{x->0} sin(3x)/(3x) = 3."
        ),
        QuizQuestion(
            courseCode = "MTH",
            question = "For a square matrix A, scalar values lambda satisfying det(A - lambda * I) = 0 are called:",
            options = listOf("Determinants", "Eigenvalues", "Trace components", "Singular matrices"),
            correctIndex = 1,
            explanation = "Roots of det(A - lambda * I) = 0 are eigenvalues of matrix A."
        ),
        QuizQuestion(
            courseCode = "MTH",
            question = "What is the integrating factor I(x) for dy/dx + 2y = e^x?",
            options = listOf("e^(2x)", "2x", "e^x", "ln(2x)"),
            correctIndex = 0,
            explanation = "I(x) = exp(integral 2 dx) = e^(2x)."
        )
    )

    private fun chmQuizQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "CHM",
            question = "According to Le Chatelier's Principle, increasing pressure on a gaseous equilibrium shifts toward:",
            options = listOf("More moles of gas", "Fewer moles of gas", "Endothermic direction", "No change"),
            correctIndex = 1,
            explanation = "Higher pressure shifts equilibrium toward fewer total moles of gas."
        ),
        QuizQuestion(
            courseCode = "CHM",
            question = "At which electrode does oxidation always occur in galvanic and electrolytic cells?",
            options = listOf("Anode", "Cathode", "Salt bridge", "SHE"),
            correctIndex = 0,
            explanation = "Oxidation always occurs at the Anode."
        ),
        QuizQuestion(
            courseCode = "CHM",
            question = "What is the pH of a 0.001 M HCl solution at 25°C?",
            options = listOf("1", "2", "3", "11"),
            correctIndex = 2,
            explanation = "pH = -log10(10^-3) = 3."
        ),
        QuizQuestion(
            courseCode = "CHM",
            question = "Which functional group is R-CHO?",
            options = listOf("Ketone", "Aldehyde", "Ester", "Carboxylic acid"),
            correctIndex = 1,
            explanation = "Aldehydes have terminal carbonyl R-CHO."
        ),
        QuizQuestion(
            courseCode = "CHM",
            question = "Hess's Law states that total enthalpy change:",
            options = listOf("Depends on path", "Is independent of the number of steps", "Is always exothermic", "Is zero"),
            correctIndex = 1,
            explanation = "Enthalpy is a state function, independent of path."
        )
    )

    private fun bioQuizQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "BIO",
            question = "Which process produces the majority of ATP during aerobic respiration?",
            options = listOf("Glycolysis", "Pyruvate decarboxylation", "Krebs Cycle", "Electron Transport Chain"),
            correctIndex = 3,
            explanation = "Oxidative phosphorylation via ETC yields ~28-32 ATP."
        ),
        QuizQuestion(
            courseCode = "BIO",
            question = "Which enzyme unwinds the double-stranded DNA helix during replication?",
            options = listOf("DNA Polymerase", "DNA Helicase", "DNA Ligase", "Topoisomerase"),
            correctIndex = 1,
            explanation = "Helicase breaks hydrogen bonds between base pairs."
        ),
        QuizQuestion(
            courseCode = "BIO",
            question = "Crossing Aa x Aa under complete dominance gives phenotypic ratio:",
            options = listOf("1:1", "1:2:1", "3:1", "9:3:3:1"),
            correctIndex = 2,
            explanation = "3 dominant phenotype : 1 recessive phenotype."
        ),
        QuizQuestion(
            courseCode = "BIO",
            question = "Primary site of protein translation is the:",
            options = listOf("Ribosome", "Lysosome", "Peroxisome", "Centrosome"),
            correctIndex = 0,
            explanation = "Ribosomes synthesize polypeptides from mRNA."
        ),
        QuizQuestion(
            courseCode = "BIO",
            question = "Depolarization of a neuron is triggered by rapid influx of:",
            options = listOf("K+", "Na+", "Ca2+", "Cl-"),
            correctIndex = 1,
            explanation = "Voltage-gated Na+ channels open allowing rapid Na+ influx."
        )
    )

    private fun gstQuizQuestions(): List<QuizQuestion> = listOf(
        QuizQuestion(
            courseCode = "GST",
            question = "What is the central role of a thesis statement?",
            options = listOf("Cite APA sources", "Declare the central argument of the essay", "Summarize conclusion", "Define words"),
            correctIndex = 1,
            explanation = "It declares the core argument or claim of the essay."
        ),
        QuizQuestion(
            courseCode = "GST",
            question = "'All my coursemates use it so it must be right' is which fallacy?",
            options = listOf("Ad Hominem", "Bandwagon", "Straw Man", "Post Hoc"),
            correctIndex = 1,
            explanation = "Bandwagon (argumentum ad populum) appeals to popularity."
        ),
        QuizQuestion(
            courseCode = "GST",
            question = "Which sentence uses correct subject-verb agreement?",
            options = listOf(
                "Neither of the students were present",
                "Either the lecturer or the students is responsible",
                "The committee of researchers is presenting its findings today",
                "Every boy and girl have their IDs"
            ),
            correctIndex = 2,
            explanation = "'Committee' takes singular verb 'is' and singular pronoun 'its'."
        ),
        QuizQuestion(
            courseCode = "GST",
            question = "What does ISBN stand for?",
            options = listOf("International Standard Book Number", "Integrated System Book Note", "Index Scientific Book", "International Serial Book Note"),
            correctIndex = 0,
            explanation = "International Standard Book Number."
        ),
        QuizQuestion(
            courseCode = "GST",
            question = "Mental biases or prejudices distorting communication are called:",
            options = listOf("Physical noise", "Physiological noise", "Psychological noise", "Semantic noise"),
            correctIndex = 2,
            explanation = "Psychological noise stems from cognitive/emotional biases."
        )
    )
}
