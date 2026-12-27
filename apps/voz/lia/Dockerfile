FROM python:3.12-slim-bookworm
ENV OPENBLAS_NUM_THREADS=1 OMP_NUM_THREADS=1 PYTHONDONTWRITEBYTECODE=1 MODELOS_VOZ=/modelos
WORKDIR /lia
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 && rm -rf /var/lib/apt/lists/*
COPY requirements.txt ./
RUN pip install --no-cache-dir --only-binary=:all: -r requirements.txt
COPY motor.py modelos.py modelos.json voz.npz ./
USER 65534:65534
ENTRYPOINT ["python", "motor.py"]
