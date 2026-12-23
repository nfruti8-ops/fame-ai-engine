FROM python:3.12-slim-bookworm AS build
COPY --from=ghcr.io/astral-sh/uv:0.9 /uv /bin/uv
WORKDIR /app
ENV UV_COMPILE_BYTECODE=1 UV_LINK_MODE=copy UV_PYTHON_DOWNLOADS=never
COPY pyproject.toml uv.lock ./
RUN --mount=type=secret,id=ca,required=false \
    if [ -s /run/secrets/ca ]; then export SSL_CERT_FILE=/run/secrets/ca; fi; \
    uv sync --frozen --no-dev --no-install-project
COPY fame fame
RUN --mount=type=secret,id=ca,required=false \
    if [ -s /run/secrets/ca ]; then export SSL_CERT_FILE=/run/secrets/ca; fi; \
    uv sync --frozen --no-dev --no-editable

FROM python:3.12-slim-bookworm
RUN useradd --uid 10001 --no-create-home fame
WORKDIR /app
COPY --from=build /app/.venv .venv
COPY alembic.ini ./
COPY database database
COPY characters characters
COPY scripts scripts
COPY apps apps
ENV PATH=/app/.venv/bin:$PATH PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 FAME_CHARACTERS_DIR=/app/characters FAME_STUDIO_DIR=/app/apps/test-studio
USER fame
EXPOSE 8000
CMD ["uvicorn", "fame.api.app:app", "--host", "0.0.0.0", "--port", "8000", "--no-server-header"]
