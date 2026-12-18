import asyncio
import json
import logging
from datetime import datetime, timezone
from uuid import uuid4

import aio_pika

from app.config import Settings
from app.models import UserProfile

logger = logging.getLogger(__name__)


class UserRegisteredPublisher:
    """Publishes user registration events to the shared marketplace exchange."""

    EXCHANGE = "marketplace.events"
    ROUTING_KEY = "user.registered"
    QUEUE = "user.registered.queue"

    def __init__(self, settings: Settings) -> None:
        self.settings = settings
        self._connection: aio_pika.abc.AbstractRobustConnection | None = None
        self._exchange: aio_pika.abc.AbstractExchange | None = None
        self._lock = asyncio.Lock()

    async def publish(self, user: UserProfile) -> None:
        try:
            exchange = await self._get_exchange()
            payload = {
                "event": "USER_REGISTERED",
                "eventId": str(uuid4()),
                "userId": user.id,
                "email": user.email,
                "firstName": user.first_name,
                "lastName": user.last_name,
                "createdAt": (user.created_at or datetime.now(timezone.utc).replace(tzinfo=None)).isoformat(),
            }
            await exchange.publish(
                aio_pika.Message(
                    body=json.dumps(payload).encode("utf-8"),
                    content_type="application/json",
                    delivery_mode=aio_pika.DeliveryMode.PERSISTENT,
                    message_id=payload["eventId"],
                    type=payload["event"],
                ),
                routing_key=self.ROUTING_KEY,
                mandatory=True,
            )
            logger.info("Published USER_REGISTERED for user %s", user.id)
        except Exception:
            # Registration is committed already; broker downtime must not make signup appear rolled back.
            logger.exception("Could not publish USER_REGISTERED for user %s", user.id)

    async def close(self) -> None:
        if self._connection is not None and not self._connection.is_closed:
            await self._connection.close()
        self._connection = None
        self._exchange = None

    async def _get_exchange(self) -> aio_pika.abc.AbstractExchange:
        async with self._lock:
            if self._connection is None or self._connection.is_closed:
                self._connection = await aio_pika.connect_robust(
                    host=self.settings.rabbitmq_host,
                    port=self.settings.rabbitmq_port,
                    login=self.settings.rabbitmq_user,
                    password=self.settings.rabbitmq_password.get_secret_value(),
                    timeout=self.settings.rabbitmq_request_timeout,
                )
                channel = await self._connection.channel(publisher_confirms=True)
                self._exchange = await channel.declare_exchange(
                    self.EXCHANGE, aio_pika.ExchangeType.TOPIC, durable=True
                )
                queue = await channel.declare_queue(self.QUEUE, durable=True)
                await queue.bind(self._exchange, routing_key=self.ROUTING_KEY)
            assert self._exchange is not None
            return self._exchange
