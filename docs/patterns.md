# Patterns - and where to find them

Each pattern points at real code.

| Pattern | Where | Notes |
|---|---|---|
| State | `journey/JourneyStateMachine.java` | Transition table; illegal moves throw. Tested in `JourneyStateMachineTest`. |
| Template Method | `channel/AbstractChannelAdapter.java` | `send()` is final: decrypt -> `render()` -> `dispatch()`; subclasses fill the steps and `parseCallback()`. |
| Strategy | `channel/ChannelAdapter.java`, `SmsAdapter`, `EmailAdapter`, `PushAdapter`, `VoiceAdapter` | One implementation per channel. |
| Factory | `channel/ChannelAdapterFactory.java` | Maps `Channel` to its adapter; adapters self-register via the injected list. |
| Repository | `*Repository.java` | Spring Data JPA. |
| Facade | `campaign/CampaignService.java` | Validation + persistence + outbox + audit in one transaction. |
| Outbox | `campaign/CampaignService.schedule`, `outbox/OutboxPublisher.java`, `OutboxEventProcessor.java` | Status change and event row commit together; published_at commits with the side effects. |
| Idempotency key | `message/IdempotencyKey.java`, `MessageDispatcher.java`, `UNIQUE(message.idempotency_key)` | Existing key -> no second send. |
| Chain of Responsibility | `journey/PreSendCheckChain.java`, `ConsentCheck`, `SuppressionCheck`, `QuietHoursCheck` | `@Order` sequence, first non-PASS short-circuits. |
| Retry with backoff | `channel/MockProviderClient.java` | `@Retryable`, 3 attempts, 1s then 2s. Separate bean so the proxy is applied. |
| Dead letter | `dlq/DeadLetter.java`, `DlqService.java`, `MessageDispatcher.java` | Written when retries are exhausted; replay endpoint. |
| Audit log | `audit/AuditService.java` | `Propagation.MANDATORY`: can only be written inside the mutation's own transaction. |
| Observer (polling) | `journey/JourneyScheduler.java` | Watches `journey_instance.next_action_at` and advances due journeys. |
| Pessimistic locking | `JourneyInstanceRepository.findForUpdate` | Serialises scheduler, replicas and patient actions per journey. |
