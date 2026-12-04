import base64
import hashlib
import hmac
import json
import secrets
import time
from fastapi import Depends, Header, HTTPException
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import get_settings
from app.db.models import User
from app.db.session import get_db

_PBKDF2_ITERATIONS = 100_000


def _b64url_encode(raw: bytes) -> str:
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode("ascii")


def _b64url_decode(encoded: str) -> bytes:
    padding = "=" * (-len(encoded) % 4)
    return base64.urlsafe_b64decode(encoded + padding)


def hash_password(password: str, salt: str | None = None) -> tuple[str, str]:
    """Derive a salted PBKDF2-SHA256 digest and return (salt_hex, hash_hex)."""
    salt_hex = salt or secrets.token_hex(16)
    dk = hashlib.pbkdf2_hmac(
        "sha256",
        password.encode("utf-8"),
        bytes.fromhex(salt_hex),
        _PBKDF2_ITERATIONS,
    )
    return salt_hex, dk.hex()


def verify_password(password: str, salt: str, expected_hash: str) -> bool:
    """Verify password against salted PBKDF2-SHA256 digest in constant time."""
    if not salt or not expected_hash:
        return False
    try:
        _, actual = hash_password(password, salt)
    except ValueError:
        return False
    return hmac.compare_digest(actual, expected_hash)


def create_access_token(user: User, expires_in_seconds: int | None = None) -> tuple[str, int]:
    """Sign a standard RFC 7519 HS256 JWT token for the authenticated user."""
    settings = get_settings()
    now = int(time.time())
    ttl = (
        expires_in_seconds
        if expires_in_seconds is not None
        else settings.jwt_expire_hours * 3600
    )
    exp = now + ttl
    header = {"alg": "HS256", "typ": "JWT"}
    payload = {
        "sub": str(user.id),
        "username": user.username,
        "phone": user.phone,
        "nickname": user.nickname,
        "role": user.role,
        "iat": now,
        "exp": exp,
    }
    head_b64 = _b64url_encode(json.dumps(header, separators=(",", ":")).encode("utf-8"))
    body_b64 = _b64url_encode(
        json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    )
    signing_input = f"{head_b64}.{body_b64}".encode("ascii")
    sig = hmac.new(settings.jwt_secret.encode("utf-8"), signing_input, hashlib.sha256).digest()
    return f"{head_b64}.{body_b64}.{_b64url_encode(sig)}", exp


def decode_access_token(token: str) -> dict:
    """Validate HS256 signature and expiration of a JWT token."""
    parts = token.strip().split(".")
    if len(parts) != 3:
        raise HTTPException(status_code=401, detail="无效的认证令牌格式")

    head_b64, body_b64, sig_b64 = parts
    try:
        header = json.loads(_b64url_decode(head_b64))
        payload = json.loads(_b64url_decode(body_b64))
        provided_sig = _b64url_decode(sig_b64)
    except Exception:
        raise HTTPException(status_code=401, detail="认证令牌解析失败")

    if header.get("alg") != "HS256":
        raise HTTPException(status_code=401, detail="不支持的签名算法")

    settings = get_settings()
    expected_sig = hmac.new(
        settings.jwt_secret.encode("utf-8"),
        f"{head_b64}.{body_b64}".encode("ascii"),
        hashlib.sha256,
    ).digest()
    if not hmac.compare_digest(provided_sig, expected_sig):
        raise HTTPException(status_code=401, detail="认证签名校验失败")

    exp = payload.get("exp")
    if not isinstance(exp, (int, float)) or exp <= time.time():
        raise HTTPException(status_code=401, detail="登录状态已过期，请重新登录")

    return payload


def _extract_bearer(authorization: str | None) -> str:
    if not authorization:
        raise HTTPException(status_code=401, detail="缺少 Authorization 请求头")
    scheme, _, token = authorization.strip().partition(" ")
    if scheme.lower() != "bearer" or not token:
        raise HTTPException(status_code=401, detail="Authorization 必须使用 Bearer Token")
    return token.strip()


async def get_current_user(
    authorization: str | None = Header(default=None),
    db: AsyncSession = Depends(get_db),
) -> User:
    token = _extract_bearer(authorization)
    payload = decode_access_token(token)
    try:
        uid = int(payload.get("sub", ""))
    except (TypeError, ValueError):
        raise HTTPException(status_code=401, detail="认证身份标识无效")
    user = await db.get(User, uid)
    if not user:
        raise HTTPException(status_code=401, detail="用户不存在或已注销")
    return user


async def verify_optional_bearer(
    authorization: str | None = Header(default=None),
    db: AsyncSession = Depends(get_db),
) -> User | None:
    """Allow anonymous web/unit access when omitted, but strictly enforce JWT if provided."""
    if not authorization or not authorization.strip():
        return None
    return await get_current_user(authorization=authorization, db=db)
