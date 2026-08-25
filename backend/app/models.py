from sqlalchemy import Column, Integer, String, Float, BigInteger, ForeignKey
from .database import Base


class SensorReading(Base):
    __tablename__ = "sensor_readings"

    id = Column(Integer, primary_key=True, index=True)
    device_id = Column(String, index=True)
    timestamp = Column(BigInteger, index=True)  # epoch seconds
    temperature = Column(Float)
    humidity = Column(Float)
    sound = Column(Integer)
    mq135 = Column(Integer)
    mq2 = Column(Integer)


class User(Base):
    __tablename__ = "users"

    id = Column(Integer, primary_key=True, index=True)
    username = Column(String, unique=True, index=True)
    password = Column(String)  # hash bcrypt


class UserDevice(Base):
    __tablename__ = "user_devices"

    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users.id"))
    device_id = Column(String, unique=True)