import time
from contextlib import asynccontextmanager
from typing import List, Optional

from dotenv import load_dotenv

load_dotenv()

from fastapi import FastAPI, Depends, HTTPException, Header
from sqlalchemy.orm import Session

from .auth import verify_password
from .database import Base, engine, SessionLocal
from .models import SensorReading, User, UserDevice
from pydantic import BaseModel

# ---------- Schemas ----------
class SensorReadingSchema(BaseModel):
    id: int
    device_id: str
    timestamp: int
    temperature: Optional[float]
    humidity: Optional[float]
    sound: Optional[int]
    mq135: Optional[int]
    mq2: Optional[int]

    class Config:
        from_attributes = True 

class LoginRequest(BaseModel):
    username: str
    password: str

class LoginResponse(BaseModel):
    token: str  # simplified: the token is just the username
    message: str

# ---------- DB Dependency ----------
def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()

def verify_ownership(username: str, device_id: str, db: Session):
    user = db.query(User).filter(User.username == username).first()
    if not user:
        return False
    
    ownership = db.query(UserDevice).filter(
        UserDevice.user_id == user.id, 
        UserDevice.device_id == device_id
    ).first()
    
    return ownership is not None

# ---------- FastAPI app ----------
@asynccontextmanager
async def lifespan(app: FastAPI):
    Base.metadata.create_all(bind=engine)
    from .mqtt_client import start_mqtt_client
    start_mqtt_client()
    yield

app = FastAPI(title="Rural IoT Backend", version="1.1.0", lifespan=lifespan)

@app.post("/login", response_model=LoginResponse)
async def login(request: LoginRequest, db: Session = Depends(get_db)):
    user = db.query(User).filter(User.username == request.username).first()
    if user and verify_password(request.password, user.password):
        return LoginResponse(token=user.username, message="Login reușit")
    raise HTTPException(status_code=401, detail="User sau parolă incorectă")

@app.get("/latest/{device_id}", response_model=SensorReadingSchema)
def get_latest_reading(
    device_id: str, 
    db: Session = Depends(get_db),
    x_auth_token: str = Header(None) # phone sends the username here
):
    if not verify_ownership(x_auth_token, device_id, db):
        raise HTTPException(status_code=403, detail="Nu aveți acces la acest senzor")

    reading = db.query(SensorReading).filter(SensorReading.device_id == device_id).order_by(SensorReading.timestamp.desc()).first()

    if not reading:
        raise HTTPException(status_code=404, detail="Dispozitiv negăsit")

    return SensorReadingSchema(
        id=reading.id,
        device_id=reading.device_id,
        timestamp=reading.timestamp,
        temperature=round(reading.temperature, 1) if reading.temperature is not None else None,
        humidity=round(reading.humidity, 1) if reading.humidity is not None else None,
        mq2=reading.mq2,
        mq135=reading.mq135,
        sound=reading.sound
    )

@app.get("/history/{device_id}", response_model=List[SensorReadingSchema])
def get_history(
    device_id: str,
    period: str = "1h",
    db: Session = Depends(get_db),
    x_auth_token: str = Header(None)
):
    if not verify_ownership(x_auth_token, device_id, db):
        raise HTTPException(status_code=403, detail="Acces interzis")

    now = int(time.time())
    seconds_back = {"1h": 3600, "1d": 86400, "30d": 2592000}.get(period, 3600)
    
    readings = db.query(SensorReading).filter(
        SensorReading.device_id == device_id,
        SensorReading.timestamp >= (now - seconds_back)
    ).order_by(SensorReading.timestamp.asc()).all()
    
    for r in readings:
        if r.temperature is not None: r.temperature = round(r.temperature, 1)
        if r.humidity is not None: r.humidity = round(r.humidity, 1)
        
    return readings