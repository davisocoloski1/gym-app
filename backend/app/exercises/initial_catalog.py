from app.exercises.models import EquipmentType

INITIAL_IMAGE_BASE_URL = (
    "https://raw.githubusercontent.com/davisocoloski1/gym-app/main/"
    "android/app/src/main/assets/exercise_images/"
)

# Each entry contains the name, equipment type, equipment and secondary groups.
type CatalogEntry = tuple[str, EquipmentType, str | None, tuple[str, ...]]

MACHINE = EquipmentType.MACHINE
FREE_WEIGHT = EquipmentType.FREE_WEIGHT
BODYWEIGHT = EquipmentType.BODYWEIGHT
OTHER = EquipmentType.OTHER

INITIAL_CATALOG: dict[str, tuple[CatalogEntry, ...]] = {
    "Peito": (
        (
            "Supino reto com barra",
            FREE_WEIGHT,
            "Barra e banco reto",
            ("Tríceps", "Ombros"),
        ),
        (
            "Supino reto com halteres",
            FREE_WEIGHT,
            "Halteres e banco reto",
            ("Tríceps", "Ombros"),
        ),
        (
            "Supino inclinado com barra",
            FREE_WEIGHT,
            "Barra e banco inclinado",
            ("Tríceps", "Ombros"),
        ),
        (
            "Supino inclinado com halteres",
            FREE_WEIGHT,
            "Halteres e banco inclinado",
            ("Tríceps", "Ombros"),
        ),
        (
            "Supino declinado",
            FREE_WEIGHT,
            "Barra e banco declinado",
            ("Tríceps", "Ombros"),
        ),
        ("Supino na máquina", MACHINE, "Máquina de supino", ("Tríceps", "Ombros")),
        ("Crucifixo com halteres", FREE_WEIGHT, "Halteres e banco", ("Ombros",)),
        ("Crucifixo na máquina (Peck Deck)", MACHINE, "Peck Deck", ("Ombros",)),
        ("Crossover na polia", MACHINE, "Polia dupla", ("Ombros",)),
        ("Flexão de braço", BODYWEIGHT, None, ("Tríceps", "Ombros", "Abdômen")),
    ),
    "Costas": (
        ("Puxada alta aberta", MACHINE, "Polia alta e barra", ("Bíceps", "Antebraços")),
        (
            "Puxada alta supinada",
            MACHINE,
            "Polia alta e barra",
            ("Bíceps", "Antebraços"),
        ),
        (
            "Puxada alta com triângulo",
            MACHINE,
            "Polia alta e triângulo",
            ("Bíceps", "Antebraços"),
        ),
        (
            "Remada baixa",
            MACHINE,
            "Polia baixa e triângulo",
            ("Bíceps", "Trapézio", "Antebraços"),
        ),
        (
            "Remada curvada com barra",
            FREE_WEIGHT,
            "Barra",
            ("Bíceps", "Trapézio", "Ombros", "Antebraços"),
        ),
        (
            "Remada unilateral com halter (Serrote)",
            FREE_WEIGHT,
            "Halter e banco",
            ("Bíceps", "Trapézio", "Ombros", "Antebraços"),
        ),
        (
            "Remada cavalinho",
            FREE_WEIGHT,
            "Barra T (cavalinho)",
            ("Bíceps", "Trapézio", "Ombros", "Antebraços"),
        ),
        (
            "Remada na máquina",
            MACHINE,
            "Máquina de remada",
            ("Bíceps", "Trapézio", "Ombros"),
        ),
        ("Barra fixa", BODYWEIGHT, "Barra fixa", ("Bíceps", "Antebraços")),
        ("Pulldown na polia", MACHINE, "Polia alta", ("Tríceps",)),
        (
            "Levantamento terra",
            FREE_WEIGHT,
            "Barra",
            (
                "Glúteos",
                "Posterior de coxa",
                "Quadríceps",
                "Trapézio",
                "Antebraços",
                "Abdômen",
            ),
        ),
    ),
    "Bíceps": (
        ("Rosca direta com barra reta", FREE_WEIGHT, "Barra reta", ("Antebraços",)),
        ("Rosca direta com barra W", FREE_WEIGHT, "Barra W", ("Antebraços",)),
        ("Rosca alternada", FREE_WEIGHT, "Halteres", ("Antebraços",)),
        ("Rosca martelo", FREE_WEIGHT, "Halteres", ("Antebraços",)),
        ("Rosca Scott", FREE_WEIGHT, "Barra W e banco Scott", ("Antebraços",)),
        ("Rosca concentrada", FREE_WEIGHT, "Halter e banco", ("Antebraços",)),
        ("Rosca na polia", MACHINE, "Polia baixa", ("Antebraços",)),
        (
            "Rosca inclinada com halteres",
            FREE_WEIGHT,
            "Halteres e banco inclinado",
            ("Antebraços",),
        ),
    ),
    "Tríceps": (
        ("Tríceps na polia com barra", MACHINE, "Polia alta e barra", ()),
        ("Tríceps na polia com corda", MACHINE, "Polia alta e corda", ()),
        ("Tríceps testa", FREE_WEIGHT, "Barra W e banco", ()),
        ("Tríceps francês", FREE_WEIGHT, "Halter", ()),
        ("Tríceps unilateral na polia", MACHINE, "Polia alta e pegador individual", ()),
        ("Tríceps coice", FREE_WEIGHT, "Halter", ()),
        ("Paralelas", BODYWEIGHT, "Barras paralelas", ("Peito", "Ombros")),
        ("Tríceps banco", BODYWEIGHT, "Banco", ("Peito", "Ombros")),
    ),
    "Ombros": (
        (
            "Desenvolvimento com halteres",
            FREE_WEIGHT,
            "Halteres",
            ("Tríceps", "Trapézio"),
        ),
        ("Desenvolvimento com barra", FREE_WEIGHT, "Barra", ("Tríceps", "Trapézio")),
        (
            "Desenvolvimento na máquina",
            MACHINE,
            "Máquina de desenvolvimento",
            ("Tríceps", "Trapézio"),
        ),
        ("Elevação lateral com halteres", FREE_WEIGHT, "Halteres", ("Trapézio",)),
        ("Elevação lateral na polia", MACHINE, "Polia baixa", ("Trapézio",)),
        ("Elevação frontal", FREE_WEIGHT, "Halteres", ("Peito",)),
        ("Crucifixo inverso", MACHINE, "Peck Deck inverso", ("Trapézio", "Costas")),
        ("Face pull", MACHINE, "Polia alta e corda", ("Trapézio", "Costas")),
    ),
    "Trapézio": (
        ("Encolhimento com halteres", FREE_WEIGHT, "Halteres", ("Antebraços",)),
        ("Encolhimento com barra", FREE_WEIGHT, "Barra", ("Antebraços",)),
        ("Remada alta", FREE_WEIGHT, "Barra", ("Ombros", "Bíceps")),
    ),
    "Quadríceps": (
        (
            "Agachamento livre",
            FREE_WEIGHT,
            "Barra e suporte",
            ("Glúteos", "Adutores", "Abdômen"),
        ),
        ("Agachamento no Smith", MACHINE, "Smith", ("Glúteos", "Adutores")),
        ("Agachamento Hack", MACHINE, "Hack squat", ("Glúteos", "Adutores")),
        ("Leg press 45°", MACHINE, "Leg press 45°", ("Glúteos", "Adutores")),
        (
            "Leg press horizontal",
            MACHINE,
            "Leg press horizontal",
            ("Glúteos", "Adutores"),
        ),
        ("Cadeira extensora", MACHINE, "Cadeira extensora", ()),
        (
            "Agachamento búlgaro",
            FREE_WEIGHT,
            "Halteres e banco",
            ("Glúteos", "Adutores"),
        ),
        ("Afundo", FREE_WEIGHT, "Halteres", ("Glúteos", "Adutores")),
        ("Passada", FREE_WEIGHT, "Halteres", ("Glúteos", "Adutores")),
    ),
    "Posterior de coxa": (
        ("Mesa flexora", MACHINE, "Mesa flexora", ()),
        ("Cadeira flexora", MACHINE, "Cadeira flexora", ()),
        ("Flexora em pé", MACHINE, "Flexora em pé", ()),
        ("Stiff", FREE_WEIGHT, "Barra", ("Glúteos", "Costas", "Antebraços")),
        (
            "Levantamento terra romeno",
            FREE_WEIGHT,
            "Barra",
            ("Glúteos", "Costas", "Antebraços"),
        ),
    ),
    "Glúteos": (
        ("Elevação pélvica", FREE_WEIGHT, "Barra e banco", ("Posterior de coxa",)),
        (
            "Glúteo na polia",
            MACHINE,
            "Polia baixa e tornozeleira",
            ("Posterior de coxa",),
        ),
        ("Cadeira abdutora", MACHINE, "Cadeira abdutora", ()),
        ("Abdução de quadril na polia", MACHINE, "Polia baixa e tornozeleira", ()),
    ),
    "Adutores": (("Cadeira adutora", MACHINE, "Cadeira adutora", ()),),
    "Panturrilhas": (
        ("Panturrilha em pé", MACHINE, "Máquina de panturrilha em pé", ()),
        ("Panturrilha sentada", MACHINE, "Máquina de panturrilha sentada", ()),
        ("Panturrilha no leg press", MACHINE, "Leg press", ()),
    ),
    "Antebraços": (
        ("Rosca de punho", FREE_WEIGHT, "Barra", ()),
        ("Rosca de punho inversa", FREE_WEIGHT, "Barra", ()),
        ("Rosca inversa", FREE_WEIGHT, "Barra", ("Bíceps",)),
    ),
    "Abdômen": (
        ("Abdominal tradicional", BODYWEIGHT, None, ()),
        ("Abdominal infra", BODYWEIGHT, None, ()),
        ("Abdominal na polia", MACHINE, "Polia alta e corda", ()),
        ("Abdominal na máquina", MACHINE, "Máquina de abdominal", ()),
        ("Elevação de pernas", BODYWEIGHT, None, ()),
        ("Prancha abdominal", BODYWEIGHT, None, ("Ombros",)),
        ("Prancha lateral", BODYWEIGHT, None, ("Ombros", "Glúteos")),
        ("Abdominal oblíquo", BODYWEIGHT, None, ()),
    ),
    "Cardio": (
        (
            "Esteira",
            MACHINE,
            "Esteira",
            ("Quadríceps", "Posterior de coxa", "Glúteos", "Panturrilhas"),
        ),
        (
            "Bicicleta ergométrica",
            MACHINE,
            "Bicicleta ergométrica",
            ("Quadríceps", "Glúteos"),
        ),
        (
            "Elíptico",
            MACHINE,
            "Elíptico",
            ("Quadríceps", "Glúteos", "Posterior de coxa", "Panturrilhas"),
        ),
        (
            "Escada",
            MACHINE,
            "Máquina de escada",
            ("Quadríceps", "Glúteos", "Panturrilhas"),
        ),
        ("Pular corda", OTHER, "Corda de pular", ("Panturrilhas", "Ombros")),
        (
            "Remo ergométrico",
            MACHINE,
            "Remo ergométrico",
            ("Costas", "Quadríceps", "Glúteos", "Bíceps"),
        ),
    ),
}
