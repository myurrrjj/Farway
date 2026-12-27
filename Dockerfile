FROM python:3.12-slim

WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 && rm -rf /var/lib/apt/lists/*

COPY backend/requirements.txt backend/constraints-tested.txt ./backend/
RUN pip install --no-cache-dir -r backend/requirements.txt -c backend/constraints-tested.txt

COPY backend ./backend
ENV PYTHONDONTWRITEBYTECODE=1
USER 10001:10001
EXPOSE 8000

CMD ["uvicorn", "backend.main:app", "--host", "0.0.0.0", "--port", "8000"]
