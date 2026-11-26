import os

DB_CONFIG = {
    "host": os.getenv("PUMP_DB_HOST", "localhost"),
    "port": int(os.getenv("PUMP_DB_PORT", "5432")),
    "dbname": os.getenv("PUMP_DB_NAME", "pump_factory"),
    "user": os.getenv("PUMP_DB_USER", "pump_user"),
    "password": os.getenv("PUMP_DB_PASSWORD", "pump_pass"),
}

DEFAULT_ASSEMBLER_RATE = 850.0