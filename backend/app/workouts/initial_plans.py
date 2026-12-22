# The order of both workouts and exercises defines the initial plan.
type WorkoutDefinition = tuple[str, tuple[str, ...]]

INITIAL_PLANS: dict[str, tuple[WorkoutDefinition, ...]] = {
    "ABCD — Musculação": (
        (
            "Peito e tríceps",
            (
                "Supino reto com barra",
                "Supino inclinado com halteres",
                "Crucifixo na máquina (Peck Deck)",
                "Crossover na polia",
                "Tríceps na polia com corda",
                "Tríceps testa",
            ),
        ),
        (
            "Costas e bíceps",
            (
                "Puxada alta aberta",
                "Remada baixa",
                "Remada unilateral com halter (Serrote)",
                "Pulldown na polia",
                "Rosca direta com barra W",
                "Rosca martelo",
            ),
        ),
        (
            "Ombros e trapézio",
            (
                "Desenvolvimento com halteres",
                "Elevação lateral com halteres",
                "Crucifixo inverso",
                "Face pull",
                "Encolhimento com halteres",
            ),
        ),
        (
            "Pernas completo",
            (
                "Agachamento livre",
                "Leg press 45°",
                "Cadeira extensora",
                "Mesa flexora",
                "Elevação pélvica",
                "Cadeira adutora",
                "Panturrilha em pé",
            ),
        ),
    ),
    "Pernas e abdômen": (
        (
            "Quadríceps e panturrilhas",
            (
                "Agachamento Hack",
                "Leg press horizontal",
                "Cadeira extensora",
                "Agachamento búlgaro",
                "Panturrilha sentada",
                "Panturrilha no leg press",
            ),
        ),
        (
            "Posterior de coxa e glúteos",
            (
                "Levantamento terra romeno",
                "Mesa flexora",
                "Elevação pélvica",
                "Glúteo na polia",
                "Cadeira abdutora",
            ),
        ),
        (
            "Abdômen",
            (
                "Abdominal tradicional",
                "Abdominal infra",
                "Abdominal na polia",
                "Abdominal oblíquo",
            ),
        ),
    ),
    "Push, Pull e Legs": (
        (
            "Push — Peito, ombros e tríceps",
            (
                "Supino reto com barra",
                "Supino inclinado com halteres",
                "Desenvolvimento na máquina",
                "Elevação lateral na polia",
                "Tríceps na polia com corda",
                "Tríceps francês",
            ),
        ),
        (
            "Pull — Costas, bíceps e posterior de ombros",
            (
                "Puxada alta com triângulo",
                "Remada curvada com barra",
                "Remada na máquina",
                "Crucifixo inverso",
                "Rosca direta com barra W",
                "Rosca inclinada com halteres",
            ),
        ),
        (
            "Legs — Membros inferiores",
            (
                "Agachamento livre",
                "Leg press 45°",
                "Stiff",
                "Cadeira flexora",
                "Cadeira abdutora",
                "Panturrilha em pé",
            ),
        ),
    ),
    "Upper e Lower": (
        (
            "Upper — Membros superiores",
            (
                "Supino reto com halteres",
                "Puxada alta aberta",
                "Remada baixa",
                "Desenvolvimento com halteres",
                "Elevação lateral com halteres",
                "Rosca alternada",
                "Tríceps na polia com barra",
            ),
        ),
        (
            "Lower — Membros inferiores",
            (
                "Agachamento no Smith",
                "Levantamento terra romeno",
                "Cadeira extensora",
                "Mesa flexora",
                "Elevação pélvica",
                "Cadeira adutora",
                "Panturrilha sentada",
            ),
        ),
    ),
    "Full Body": (
        (
            "Full Body — Corpo inteiro",
            (
                "Agachamento livre",
                "Supino reto com halteres",
                "Remada baixa",
                "Levantamento terra romeno",
                "Desenvolvimento com halteres",
                "Panturrilha em pé",
                "Abdominal na máquina",
            ),
        ),
    ),
}

INITIAL_CARDIO_EXERCISE = "Esteira"
INITIAL_CARDIO_DURATION_SECONDS = 20 * 60
INITIAL_CARDIO_DISTANCE_METERS = 2000
