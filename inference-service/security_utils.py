"""Request-context and role-check helpers for the inference service."""

from functools import wraps
from flask import request, g
import logging

logger = logging.getLogger(__name__)

USER_ID_HEADER = "X-User-ID"
USER_EMAIL_HEADER = "X-User-Email"
USER_ROLE_HEADER = "X-User-Role"
TRACE_ID_HEADER = "X-Trace-ID"

ROLE_ADMIN = "ADMIN"
ROLE_VIEWER = "VIEWER"


def get_user_id() -> str:
    """Return the user ID from the current request headers."""

    return request.headers.get(USER_ID_HEADER, None)


def get_email() -> str:
    """Return the user email from the current request headers."""

    return request.headers.get(USER_EMAIL_HEADER, None)


def get_role() -> str:
    """Return the user role from the current request headers."""

    return request.headers.get(USER_ROLE_HEADER, "")


def get_trace_id() -> str:
    """Return the current trace ID from Flask request context."""

    return getattr(g, "trace_id", "-")


def log_request_context():
    """Log the incoming request metadata for audit and tracing."""

    logger.info("Inbound request",
                extra={
                    "method": request.method,
                    "path": request.path,
                    "user_email": get_email(),
                    "role": get_role(),
                    "trace_id": get_trace_id(),
                })


def require_role(*required_roles):
    """Require at least one role from the provided role list."""

    def decorator(f):
        @wraps(f)
        def decorated_function(*args, **kwargs):
            user_id = get_user_id()
            user_role = get_role()

            if not any(user_role.upper() == role.upper() for role in required_roles):
                logger.warning(
                    "Access denied",
                    extra={"user_id": user_id, "required": required_roles, "actual": user_role}
                )
                return {
                    "error": "Forbidden",
                    "message": f"Access denied: One of roles {required_roles} required"
                }, 403

            logger.debug("Access granted", extra={"user_id": user_id, "function": f.__name__})
            return f(*args, **kwargs)
        return decorated_function
    return decorator


def require_admin(f):
    """Require the ADMIN role for the decorated handler."""

    return require_role(ROLE_ADMIN)(f)
