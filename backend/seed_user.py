# Creates (or updates) a user with a hashed password and links it to a device.
# Usage: python seed_user.py <username> <password> <device_id>
import sys

from app.auth import hash_password
from app.database import Base, SessionLocal, engine
from app.models import User, UserDevice


def seed(username: str, password: str, device_id: str) -> None:
    Base.metadata.create_all(bind=engine)
    db = SessionLocal()
    try:
        user = db.query(User).filter(User.username == username).first()
        if user:
            user.password = hash_password(password)
        else:
            user = User(username=username, password=hash_password(password))
            db.add(user)
            db.flush()

        if not db.query(UserDevice).filter(UserDevice.device_id == device_id).first():
            db.add(UserDevice(user_id=user.id, device_id=device_id))

        db.commit()
        print(f"[OK] user '{username}' -> device '{device_id}'")
    finally:
        db.close()


if __name__ == "__main__":
    if len(sys.argv) != 4:
        print("Usage: python seed_user.py <username> <password> <device_id>")
        sys.exit(1)
    seed(sys.argv[1], sys.argv[2], sys.argv[3])
