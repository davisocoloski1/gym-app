from alembic import context
from sqlalchemy import create_engine
from sqlalchemy.pool import NullPool

from app.auth import models as auth_models  # noqa: F401
from app.core.config import get_settings
from app.db.base import Base
from app.db.session import postgres_url
from app.exercises import models as exercise_models  # noqa: F401
from app.sessions import models as session_models  # noqa: F401
from app.users import models as user_models  # noqa: F401
from app.validation import models as validation_models  # noqa: F401
from app.workouts import models as workout_models  # noqa: F401

target_metadata = Base.metadata


def run_migrations_offline() -> None:
    settings = get_settings()
    url = postgres_url(settings.database_url_unpooled.get_secret_value())
    context.configure(
        url=url,
        target_metadata=target_metadata,
        literal_binds=True,
        dialect_opts={"paramstyle": "named"},
    )
    with context.begin_transaction():
        context.run_migrations()


def run_migrations_online() -> None:
    settings = get_settings()
    url = postgres_url(settings.database_url_unpooled.get_secret_value())
    engine = create_engine(url, poolclass=NullPool)
    try:
        with engine.connect() as connection:
            context.configure(connection=connection, target_metadata=target_metadata)
            with context.begin_transaction():
                context.run_migrations()
    finally:
        engine.dispose()


if context.is_offline_mode():
    run_migrations_offline()
else:
    run_migrations_online()
