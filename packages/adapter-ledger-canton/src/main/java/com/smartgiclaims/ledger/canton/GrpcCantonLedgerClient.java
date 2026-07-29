package com.smartgiclaims.ledger.canton;

import com.daml.ledger.api.v2.CommandServiceOuterClass.SubmitAndWaitForTransactionRequest;
import com.daml.ledger.api.v2.CommandServiceOuterClass.SubmitAndWaitForTransactionResponse;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetActiveContractsRequest;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetActiveContractsResponse;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetLedgerEndRequest;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetLedgerEndResponse;
import com.daml.ledger.api.v2.TransactionOuterClass.Transaction;
import com.daml.ledger.api.v2.UpdateServiceOuterClass.GetUpdateByIdRequest;
import com.daml.ledger.api.v2.UpdateServiceOuterClass.GetUpdateResponse;
import com.daml.ledger.api.v2.UpdateServiceOuterClass.GetUpdatesRequest;
import com.daml.ledger.api.v2.UpdateServiceOuterClass.GetUpdatesResponse;
import com.daml.ledger.javaapi.data.Bool;
import com.daml.ledger.javaapi.data.CommandsSubmission;
import com.daml.ledger.javaapi.data.ContractId;
import com.daml.ledger.javaapi.data.CreateCommand;
import com.daml.ledger.javaapi.data.CreatedEvent;
import com.daml.ledger.javaapi.data.CumulativeFilter;
import com.daml.ledger.javaapi.data.DamlEnum;
import com.daml.ledger.javaapi.data.DamlList;
import com.daml.ledger.javaapi.data.DamlOptional;
import com.daml.ledger.javaapi.data.DamlRecord;
import com.daml.ledger.javaapi.data.EventFormat;
import com.daml.ledger.javaapi.data.ExerciseCommand;
import com.daml.ledger.javaapi.data.Filter;
import com.daml.ledger.javaapi.data.Identifier;
import com.daml.ledger.javaapi.data.Int64;
import com.daml.ledger.javaapi.data.Party;
import com.daml.ledger.javaapi.data.Text;
import com.daml.ledger.javaapi.data.Timestamp;
import com.daml.ledger.javaapi.data.TransactionFormat;
import com.daml.ledger.javaapi.data.TransactionShape;
import com.daml.ledger.javaapi.data.UpdateFormat;
import com.daml.ledger.javaapi.data.Value;
import com.google.protobuf.Message;
import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.protobuf.ProtoUtils;
import io.grpc.stub.ClientCalls;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

final class GrpcCantonLedgerClient implements CantonLedgerClient {
  private static final String COMMAND_SERVICE = "com.daml.ledger.api.v2.CommandService";
  private static final String STATE_SERVICE = "com.daml.ledger.api.v2.StateService";
  private static final String UPDATE_SERVICE = "com.daml.ledger.api.v2.UpdateService";
  private static final String POLICY_MODULE = "SmartGI.Policy";
  private static final String POLICY_ENTITY = "DigitalPolicyAsset";

  private final String host;
  private final int port;
  private final String applicationId;
  private final String packageId;
  private final String readerParty;
  private final List<String> readParties;
  private final Duration timeout;
  private final Clock clock;

  GrpcCantonLedgerClient(
      String host,
      int port,
      String applicationId,
      String packageId,
      String readerParty,
      Duration timeout,
      Clock clock) {
    this(host, port, applicationId, packageId, readerParty, List.of(readerParty), timeout, clock);
  }

  GrpcCantonLedgerClient(
      String host,
      int port,
      String applicationId,
      String packageId,
      String readerParty,
      List<String> readParties,
      Duration timeout,
      Clock clock) {
    this.host = requireText(host, "host");
    if (port < 1 || port > 65_535) {
      throw new IllegalArgumentException("port must be between 1 and 65535");
    }
    this.port = port;
    this.applicationId = requireText(applicationId, "applicationId");
    this.packageId = requireText(packageId, "packageId");
    this.readerParty = requireText(readerParty, "readerParty");
    this.readParties =
        List.copyOf(Objects.requireNonNull(readParties, "readParties must not be null"));
    if (this.readParties.isEmpty()) {
      throw new IllegalArgumentException("readParties must not be empty");
    }
    this.timeout = Objects.requireNonNull(timeout, "timeout must not be null");
    if (timeout.isZero() || timeout.isNegative()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  @Override
  public String readVersion() {
    return CantonLedgerApiProbe.readVersion(host, port, timeout);
  }

  @Override
  public Optional<CantonLedgerTransaction> findTransactionByCommandId(String commandId) {
    requireText(commandId, "commandId");
    return withChannel(
        channel -> findRawTransactionByCommandId(channel, commandId).map(this::transaction));
  }

  @Override
  public Optional<CantonLedgerTransaction> findTransactionByUpdateId(String updateId) {
    requireText(updateId, "updateId");
    return withChannel(
        channel -> {
          GetUpdateByIdRequest request =
              GetUpdateByIdRequest.newBuilder()
                  .setUpdateId(updateId)
                  .setUpdateFormat(updateFormat())
                  .build();
          try {
            GetUpdateResponse response =
                ClientCalls.blockingUnaryCall(
                    channel,
                    unaryMethod(
                        UPDATE_SERVICE,
                        "GetUpdateById",
                        GetUpdateByIdRequest.getDefaultInstance(),
                        GetUpdateResponse.getDefaultInstance()),
                    callOptions(),
                    request);
            return response.hasTransaction()
                ? Optional.of(transaction(response.getTransaction()))
                : Optional.empty();
          } catch (StatusRuntimeException exception) {
            if (exception.getStatus().getCode() == Status.Code.NOT_FOUND) {
              return Optional.empty();
            }
            throw exception;
          }
        });
  }

  @Override
  public Optional<CantonPolicySnapshot> findPolicy(com.smartgiclaims.domain.PolicyId policyId) {
    Objects.requireNonNull(policyId, "policyId must not be null");
    return withChannel(
        channel -> {
          GetActiveContractsRequest request =
              GetActiveContractsRequest.newBuilder()
                  .setActiveAtOffset(ledgerEnd(channel))
                  .setEventFormat(eventFormat().toProto())
                  .build();
          Iterator<GetActiveContractsResponse> responses =
              ClientCalls.blockingServerStreamingCall(
                  channel,
                  serverStreamingMethod(
                      STATE_SERVICE,
                      "GetActiveContracts",
                      GetActiveContractsRequest.getDefaultInstance(),
                      GetActiveContractsResponse.getDefaultInstance()),
                  callOptions(),
                  request);
          List<CantonPolicySnapshot> matches = new ArrayList<>();
          while (responses.hasNext()) {
            GetActiveContractsResponse response = responses.next();
            if (!response.hasActiveContract() || !response.getActiveContract().hasCreatedEvent()) {
              continue;
            }
            CreatedEvent event =
                CreatedEvent.fromProto(response.getActiveContract().getCreatedEvent());
            if (isPolicy(event)
                && textField(event, "policyId").equals(policyId.value().toString())) {
              matches.add(policy(event, clock.instant()));
            }
          }
          if (matches.size() > 1) {
            throw new IllegalStateException(
                "multiple active Canton policies share policy ID " + policyId);
          }
          return matches.stream().findFirst();
        });
  }

  @Override
  public CantonLedgerTransaction issuePolicy(CantonPolicyCreation creation) {
    Objects.requireNonNull(creation, "creation must not be null");
    return withChannel(
        channel -> {
          DamlRecord policy = policyRecord(creation);
          CommandsSubmission commands =
              CommandsSubmission.create(
                      applicationId,
                      creation.commandId(),
                      Optional.empty(),
                      List.of(new CreateCommand(policyTemplateReference(), policy)))
                  .withWorkflowId(creation.workflowId())
                  .withActAs(creation.issuerParty());
          SubmitAndWaitForTransactionResponse response =
              ClientCalls.blockingUnaryCall(
                  channel,
                  unaryMethod(
                      COMMAND_SERVICE,
                      "SubmitAndWaitForTransaction",
                      SubmitAndWaitForTransactionRequest.getDefaultInstance(),
                      SubmitAndWaitForTransactionResponse.getDefaultInstance()),
                  callOptions(),
                  SubmitAndWaitForTransactionRequest.newBuilder()
                      .setCommands(commands.toProto())
                      .build());
          if (!response.hasTransaction()) {
            throw new IllegalStateException("Canton returned no transaction for policy creation");
          }
          return transaction(response.getTransaction());
        });
  }

  private DamlRecord policyRecord(CantonPolicyCreation creation) {
    var command = creation.command();
    Identifier policyStatusId = new Identifier(packageId, POLICY_MODULE, "PolicyStatus");
    List<Value> reviewerValues =
        creation.reviewerParties().stream().map(Party::new).map(Value.class::cast).toList();
    return new DamlRecord(
        new DamlRecord.Field("issuer", new Party(creation.issuerParty())),
        new DamlRecord.Field("policyholder", new Party(creation.policyholderParty())),
        new DamlRecord.Field("policyId", new Text(command.policyId().value().toString())),
        new DamlRecord.Field("productVersion", new Text(command.productVersion())),
        new DamlRecord.Field(
            "coverStartsAt", Timestamp.fromInstant(command.coverWindow().startsAt())),
        new DamlRecord.Field("coverEndsAt", Timestamp.fromInstant(command.coverWindow().endsAt())),
        new DamlRecord.Field("locationCommitment", new Text(command.locationCommitment())),
        new DamlRecord.Field(
            "rainfallThresholdMillimetres", new Int64(command.rainfallThresholdMillimetres())),
        new DamlRecord.Field("payoutCapMinorUnits", new Int64(command.payoutCap().minorUnits())),
        new DamlRecord.Field("metadataHash", new Text(command.metadataHash())),
        new DamlRecord.Field("status", new DamlEnum(policyStatusId, "Active")),
        new DamlRecord.Field("oracle", DamlOptional.of(new Party(creation.oracleParty()))),
        new DamlRecord.Field("processedEventIds", DamlOptional.of(DamlList.of())),
        new DamlRecord.Field("reviewers", DamlOptional.of(DamlList.of(reviewerValues))),
        new DamlRecord.Field(
            "payoutOperator", DamlOptional.of(new Party(creation.payoutOperatorParty()))),
        new DamlRecord.Field("claimDecision", DamlOptional.EMPTY),
        new DamlRecord.Field("decisionReason", DamlOptional.EMPTY),
        new DamlRecord.Field("activeReviewId", DamlOptional.EMPTY),
        new DamlRecord.Field("reviewVoters", DamlOptional.of(DamlList.of())),
        new DamlRecord.Field("processedPayoutIds", DamlOptional.of(DamlList.of())),
        new DamlRecord.Field("payoutStatus", DamlOptional.EMPTY),
        new DamlRecord.Field("settlementReferenceHash", DamlOptional.EMPTY));
  }

  private CantonLedgerTransaction transaction(Transaction transaction) {
    Instant recordedAt =
        transaction.hasRecordTime()
            ? Instant.ofEpochSecond(
                transaction.getRecordTime().getSeconds(), transaction.getRecordTime().getNanos())
            : clock.instant();
    List<CreatedEvent> policies =
        transaction.getEventsList().stream()
            .filter(com.daml.ledger.api.v2.EventOuterClass.Event::hasCreated)
            .map(event -> CreatedEvent.fromProto(event.getCreated()))
            .filter(this::isPolicy)
            .toList();
    if (policies.size() != 1) {
      throw new IllegalStateException(
          "expected one policy event in Canton transaction, received " + policies.size());
    }
    return new CantonLedgerTransaction(
        requireText(transaction.getUpdateId(), "updateId"),
        transaction.getOffset(),
        transaction.getCommandId(),
        transaction.getWorkflowId(),
        policy(policies.getFirst(), recordedAt),
        recordedAt);
  }

  private CantonPolicySnapshot policy(CreatedEvent event, Instant updatedAt) {
    return new CantonPolicySnapshot(
        event.getContractId(),
        new com.smartgiclaims.domain.PolicyId(
            java.util.UUID.fromString(textField(event, "policyId"))),
        policyStatus(enumField(event, "status").getConstructor()),
        optionalEnum(event, "claimDecision").map(GrpcCantonLedgerClient::claimStatus),
        optionalEnum(event, "payoutStatus").map(GrpcCantonLedgerClient::payoutStatus),
        optionalEnum(event, "decisionReason")
            .map(GrpcCantonLedgerClient::reasonCode)
            .orElse(com.smartgiclaims.domain.ReasonCode.POLICY_ACTIVE),
        textField(event, "productVersion"),
        com.smartgiclaims.domain.Money.inr(int64Field(event, "payoutCapMinorUnits")),
        textField(event, "locationCommitment"),
        updatedAt);
  }

  @Override
  public CantonLedgerTransaction submitObservation(
      CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ObservationCommand>
          submission,
      String oracleParty,
      String observationCommandId) {
    Objects.requireNonNull(submission, "submission must not be null");
    requireText(oracleParty, "oracleParty");
    requireText(observationCommandId, "observationCommandId");
    return withChannel(
        channel -> {
          String observationContractId =
              findRawTransactionByCommandId(channel, observationCommandId)
                  .map(this::observationContractId)
                  .orElseGet(
                      () ->
                          createObservation(
                              channel, submission, oracleParty, observationCommandId));
          ExerciseCommand evaluate =
              new ExerciseCommand(
                  policyTemplateReference(),
                  submission.policy().contractId(),
                  "EvaluateObservation",
                  new DamlRecord(
                      new DamlRecord.Field(
                          "observationCid", new ContractId(observationContractId))));
          try {
            return transaction(
                submit(
                    channel,
                    CommandsSubmission.create(
                            applicationId,
                            submission.commandId(),
                            Optional.empty(),
                            List.of(evaluate))
                        .withWorkflowId(submission.workflowId())
                        .withActAs(submission.controllerParty())));
          } catch (StatusRuntimeException exception) {
            throw rejected(exception);
          }
        });
  }

  @Override
  public CantonLedgerTransaction requestReview(
      CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ReviewRequestCommand>
          submission) {
    Objects.requireNonNull(submission, "submission must not be null");
    var command = submission.command();
    ExerciseCommand choice =
        new ExerciseCommand(
            policyTemplateReference(),
            submission.policy().contractId(),
            "RequestReview",
            new DamlRecord(
                new DamlRecord.Field("reviewId", new Text(command.reviewId().value().toString())),
                new DamlRecord.Field("reasonHash", new Text(command.reasonHash())),
                new DamlRecord.Field("requestedAt", Timestamp.fromInstant(command.requestedAt()))));
    return submitChoice(submission, choice);
  }

  @Override
  public CantonLedgerTransaction submitReviewDecision(
      CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ReviewDecisionCommand>
          submission) {
    Objects.requireNonNull(submission, "submission must not be null");
    var command = submission.command();
    ExerciseCommand choice =
        new ExerciseCommand(
            policyTemplateReference(),
            submission.policy().contractId(),
            "SubmitReviewDecision",
            new DamlRecord(
                new DamlRecord.Field("reviewId", new Text(command.reviewId().value().toString())),
                new DamlRecord.Field("reviewer", new Party(submission.controllerParty())),
                new DamlRecord.Field("approved", Bool.of(command.approved())),
                new DamlRecord.Field("reasonHash", new Text(command.reasonHash())),
                new DamlRecord.Field("decidedAt", Timestamp.fromInstant(command.decidedAt()))));
    return submitChoice(submission, choice);
  }

  @Override
  public CantonLedgerTransaction recordSettlement(
      CantonCommandSubmission<com.smartgiclaims.application.port.ledger.SettlementCommand>
          submission) {
    Objects.requireNonNull(submission, "submission must not be null");
    var command = submission.command();
    ExerciseCommand choice =
        new ExerciseCommand(
            policyTemplateReference(),
            submission.policy().contractId(),
            "RecordSettlement",
            new DamlRecord(
                new DamlRecord.Field("payoutId", new Text(command.payoutId().value().toString())),
                new DamlRecord.Field("operator", new Party(submission.controllerParty())),
                new DamlRecord.Field("succeeded", Bool.of(command.succeeded())),
                new DamlRecord.Field("referenceHash", new Text(command.referenceHash())),
                new DamlRecord.Field("recordedAt", Timestamp.fromInstant(command.recordedAt()))));
    return submitChoice(submission, choice);
  }

  @Override
  public CantonReconciliationPage reconcile(long afterOffset, int limit) {
    if (afterOffset < 0) {
      throw new IllegalArgumentException("afterOffset must not be negative");
    }
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be positive");
    }
    return withChannel(
        channel -> {
          long currentLedgerEnd = ledgerEnd(channel);
          if (afterOffset >= currentLedgerEnd) {
            return new CantonReconciliationPage(currentLedgerEnd, List.of(), false);
          }
          GetUpdatesRequest request =
              GetUpdatesRequest.newBuilder()
                  .setBeginExclusive(afterOffset)
                  .setEndInclusive(currentLedgerEnd)
                  .setUpdateFormat(updateFormat())
                  .build();
          Iterator<GetUpdatesResponse> responses =
              ClientCalls.blockingServerStreamingCall(
                  channel,
                  serverStreamingMethod(
                      UPDATE_SERVICE,
                      "GetUpdates",
                      GetUpdatesRequest.getDefaultInstance(),
                      GetUpdatesResponse.getDefaultInstance()),
                  callOptions(),
                  request);
          List<CantonLedgerTransaction> transactions = new ArrayList<>();
          while (responses.hasNext() && transactions.size() <= limit) {
            GetUpdatesResponse response = responses.next();
            if (response.hasTransaction() && containsApplicationPolicy(response.getTransaction())) {
              transactions.add(transaction(response.getTransaction()));
            }
          }
          boolean hasMore = transactions.size() > limit;
          List<CantonLedgerTransaction> page =
              hasMore ? List.copyOf(transactions.subList(0, limit)) : List.copyOf(transactions);
          long nextOffset = hasMore || !page.isEmpty() ? page.getLast().offset() : currentLedgerEnd;
          return new CantonReconciliationPage(nextOffset, page, hasMore);
        });
  }

  private <T> CantonLedgerTransaction submitChoice(
      CantonCommandSubmission<T> submission, ExerciseCommand choice) {
    return withChannel(
        channel -> {
          try {
            return transaction(
                submit(
                    channel,
                    CommandsSubmission.create(
                            applicationId,
                            submission.commandId(),
                            Optional.empty(),
                            List.of(choice))
                        .withWorkflowId(submission.workflowId())
                        .withActAs(submission.controllerParty())));
          } catch (StatusRuntimeException exception) {
            throw rejected(exception);
          }
        });
  }

  private String createObservation(
      ManagedChannel channel,
      CantonCommandSubmission<com.smartgiclaims.application.port.ledger.ObservationCommand>
          submission,
      String oracleParty,
      String observationCommandId) {
    var command = submission.command();
    DamlRecord observation =
        new DamlRecord(
            new DamlRecord.Field("oracle", new Party(oracleParty)),
            new DamlRecord.Field("issuer", new Party(submission.controllerParty())),
            new DamlRecord.Field("eventId", new Text(command.eventId())),
            new DamlRecord.Field("observedAt", Timestamp.fromInstant(command.observedAt())),
            new DamlRecord.Field(
                "locationCommitment", new Text(submission.policy().locationCommitment())),
            new DamlRecord.Field("rainfallMillimetres", new Int64(command.rainfallMillimetres())),
            new DamlRecord.Field("sourceHash", new Text(command.sourceHash())));
    Transaction transaction =
        submit(
            channel,
            CommandsSubmission.create(
                    applicationId,
                    observationCommandId,
                    Optional.empty(),
                    List.of(new CreateCommand(observationTemplateReference(), observation)))
                .withWorkflowId(submission.workflowId() + ":observation")
                .withActAs(oracleParty));
    return observationContractId(transaction);
  }

  private Transaction submit(ManagedChannel channel, CommandsSubmission commands) {
    SubmitAndWaitForTransactionResponse response =
        ClientCalls.blockingUnaryCall(
            channel,
            unaryMethod(
                COMMAND_SERVICE,
                "SubmitAndWaitForTransaction",
                SubmitAndWaitForTransactionRequest.getDefaultInstance(),
                SubmitAndWaitForTransactionResponse.getDefaultInstance()),
            callOptions(),
            SubmitAndWaitForTransactionRequest.newBuilder()
                .setCommands(commands.toProto())
                .build());
    if (!response.hasTransaction()) {
      throw new IllegalStateException("Canton returned no transaction for command submission");
    }
    return response.getTransaction();
  }

  private Optional<Transaction> findRawTransactionByCommandId(
      ManagedChannel channel, String commandId) {
    long endInclusive = ledgerEnd(channel);
    if (endInclusive == 0) {
      return Optional.empty();
    }
    GetUpdatesRequest request =
        GetUpdatesRequest.newBuilder()
            .setBeginExclusive(0)
            .setEndInclusive(endInclusive)
            .setUpdateFormat(updateFormat())
            .setDescendingOrder(true)
            .build();
    Iterator<GetUpdatesResponse> responses =
        ClientCalls.blockingServerStreamingCall(
            channel,
            serverStreamingMethod(
                UPDATE_SERVICE,
                "GetUpdates",
                GetUpdatesRequest.getDefaultInstance(),
                GetUpdatesResponse.getDefaultInstance()),
            callOptions(),
            request);
    while (responses.hasNext()) {
      GetUpdatesResponse response = responses.next();
      if (response.hasTransaction() && response.getTransaction().getCommandId().equals(commandId)) {
        return Optional.of(response.getTransaction());
      }
    }
    return Optional.empty();
  }

  private String observationContractId(Transaction transaction) {
    List<CreatedEvent> observations =
        transaction.getEventsList().stream()
            .filter(com.daml.ledger.api.v2.EventOuterClass.Event::hasCreated)
            .map(event -> CreatedEvent.fromProto(event.getCreated()))
            .filter(event -> event.getTemplateId().equals(observationTemplateId()))
            .toList();
    if (observations.size() != 1) {
      throw new IllegalStateException(
          "expected one observation event in Canton transaction, received " + observations.size());
    }
    return observations.getFirst().getContractId();
  }

  private CantonCommandRejectedException rejected(StatusRuntimeException exception) {
    String description = Optional.ofNullable(exception.getStatus().getDescription()).orElse("");
    com.smartgiclaims.domain.ReasonCode reasonCode =
        rejectionReason(description).orElseThrow(() -> exception);
    return new CantonCommandRejectedException(reasonCode, description, exception);
  }

  private static Optional<com.smartgiclaims.domain.ReasonCode> rejectionReason(String message) {
    String normalized = message.toLowerCase(java.util.Locale.ROOT);
    if (normalized.contains("weather event was already processed")) {
      return Optional.of(com.smartgiclaims.domain.ReasonCode.DUPLICATE_EVENT);
    }
    if (normalized.contains("review was already requested")) {
      return Optional.of(com.smartgiclaims.domain.ReasonCode.REVIEW_ALREADY_REQUESTED);
    }
    if (normalized.contains("reviewer already voted")) {
      return Optional.of(com.smartgiclaims.domain.ReasonCode.REVIEWER_ALREADY_VOTED);
    }
    if (normalized.contains("payout was already processed")) {
      return Optional.of(com.smartgiclaims.domain.ReasonCode.DUPLICATE_PAYOUT);
    }
    if (normalized.contains("does not match policy oracle")
        || normalized.contains("reviewer is not configured")
        || normalized.contains("payout operator is not configured")
        || normalized.contains("requires authorizers")) {
      return Optional.of(com.smartgiclaims.domain.ReasonCode.UNAUTHORIZED_ACTOR);
    }
    return Optional.empty();
  }

  private boolean isPolicy(CreatedEvent event) {
    return event.getTemplateId().equals(policyTemplateId());
  }

  private boolean containsApplicationPolicy(Transaction transaction) {
    return transaction.getEventsList().stream()
        .filter(com.daml.ledger.api.v2.EventOuterClass.Event::hasCreated)
        .map(event -> CreatedEvent.fromProto(event.getCreated()))
        .filter(this::isPolicy)
        .map(event -> textField(event, "policyId"))
        .anyMatch(GrpcCantonLedgerClient::isUuid);
  }

  private static boolean isUuid(String value) {
    try {
      java.util.UUID.fromString(value);
      return true;
    } catch (IllegalArgumentException exception) {
      return false;
    }
  }

  private Identifier policyTemplateReference() {
    return new Identifier("#smart-gi-claims", POLICY_MODULE, POLICY_ENTITY);
  }

  private Identifier policyTemplateId() {
    return new Identifier(packageId, POLICY_MODULE, POLICY_ENTITY);
  }

  private Identifier observationTemplateReference() {
    return new Identifier("#smart-gi-claims", POLICY_MODULE, "OracleObservation");
  }

  private Identifier observationTemplateId() {
    return new Identifier(packageId, POLICY_MODULE, "OracleObservation");
  }

  private EventFormat eventFormat() {
    CumulativeFilter filter =
        new CumulativeFilter(
            Map.of(), Map.of(), Optional.of(Filter.Wildcard.HIDE_CREATED_EVENT_BLOB));
    Map<String, Filter> filters =
        readParties.stream()
            .collect(
                java.util.stream.Collectors.toUnmodifiableMap(party -> party, party -> filter));
    return new EventFormat(filters, Optional.empty(), true);
  }

  private com.daml.ledger.api.v2.TransactionFilterOuterClass.UpdateFormat updateFormat() {
    TransactionFormat transactionFormat =
        new TransactionFormat(eventFormat(), TransactionShape.ACS_DELTA);
    return new UpdateFormat(Optional.of(transactionFormat), Optional.empty(), Optional.empty())
        .toProto();
  }

  private long ledgerEnd(ManagedChannel channel) {
    GetLedgerEndResponse response =
        ClientCalls.blockingUnaryCall(
            channel,
            unaryMethod(
                STATE_SERVICE,
                "GetLedgerEnd",
                GetLedgerEndRequest.getDefaultInstance(),
                GetLedgerEndResponse.getDefaultInstance()),
            callOptions(),
            GetLedgerEndRequest.getDefaultInstance());
    return response.getOffset();
  }

  private <T> T withChannel(Function<ManagedChannel, T> action) {
    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      return action.apply(channel);
    } finally {
      channel.shutdownNow();
      try {
        channel.awaitTermination(5, TimeUnit.SECONDS);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
      }
    }
  }

  private CallOptions callOptions() {
    return CallOptions.DEFAULT.withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS);
  }

  private static String textField(CreatedEvent event, String fieldName) {
    if (event.getArguments().getFieldsMap().get(fieldName) instanceof Text value) {
      return value.getValue();
    }
    throw new IllegalStateException(fieldName + " is not Daml text");
  }

  private static long int64Field(CreatedEvent event, String fieldName) {
    if (event.getArguments().getFieldsMap().get(fieldName) instanceof Int64 value) {
      return value.getValue();
    }
    throw new IllegalStateException(fieldName + " is not a Daml Int64");
  }

  private static DamlEnum enumField(CreatedEvent event, String fieldName) {
    if (event.getArguments().getFieldsMap().get(fieldName) instanceof DamlEnum value) {
      return value;
    }
    throw new IllegalStateException(fieldName + " is not a Daml enum");
  }

  private static Optional<String> optionalEnum(CreatedEvent event, String fieldName) {
    Value field = event.getArguments().getFieldsMap().get(fieldName);
    if (field == null) {
      return Optional.empty();
    }
    if (!(field instanceof DamlOptional value)) {
      throw new IllegalStateException(fieldName + " is not a Daml optional");
    }
    return value
        .getValue()
        .filter(DamlEnum.class::isInstance)
        .map(DamlEnum.class::cast)
        .map(DamlEnum::getConstructor);
  }

  private static com.smartgiclaims.domain.PolicyStatus policyStatus(String value) {
    return switch (value) {
      case "Active" -> com.smartgiclaims.domain.PolicyStatus.ACTIVE;
      case "Claimed" -> com.smartgiclaims.domain.PolicyStatus.CLAIMED;
      case "Cancelled" -> com.smartgiclaims.domain.PolicyStatus.CANCELLED;
      case "ClaimInProgress" -> com.smartgiclaims.domain.PolicyStatus.CLAIM_IN_PROGRESS;
      default -> throw new IllegalStateException("unsupported Canton policy status: " + value);
    };
  }

  private static com.smartgiclaims.domain.ClaimStatus claimStatus(String value) {
    return switch (value) {
      case "ClaimAuthorized" -> com.smartgiclaims.domain.ClaimStatus.CLAIM_AUTHORIZED;
      case "ClaimDenied" -> com.smartgiclaims.domain.ClaimStatus.CLAIM_DENIED;
      case "ManualReviewRequired" -> com.smartgiclaims.domain.ClaimStatus.MANUAL_REVIEW_REQUIRED;
      case "ReviewApproved" -> com.smartgiclaims.domain.ClaimStatus.REVIEW_APPROVED;
      case "ReviewDenied" -> com.smartgiclaims.domain.ClaimStatus.REVIEW_DENIED;
      default -> throw new IllegalStateException("unsupported Canton claim status: " + value);
    };
  }

  private static com.smartgiclaims.domain.PayoutStatus payoutStatus(String value) {
    return switch (value) {
      case "NotRequested" -> com.smartgiclaims.domain.PayoutStatus.NOT_REQUESTED;
      case "PayoutFailed" -> com.smartgiclaims.domain.PayoutStatus.PAYOUT_FAILED;
      case "ClaimSettled" -> com.smartgiclaims.domain.PayoutStatus.CLAIM_SETTLED;
      default -> throw new IllegalStateException("unsupported Canton payout status: " + value);
    };
  }

  private static com.smartgiclaims.domain.ReasonCode reasonCode(String value) {
    return switch (value) {
      case "ThresholdMet" -> com.smartgiclaims.domain.ReasonCode.THRESHOLD_MET;
      case "ThresholdNotMet" -> com.smartgiclaims.domain.ReasonCode.THRESHOLD_NOT_MET;
      case "OutsideCoverWindow" -> com.smartgiclaims.domain.ReasonCode.OUTSIDE_COVER_WINDOW;
      case "ManualReviewRequiredReason" ->
          com.smartgiclaims.domain.ReasonCode.MANUAL_REVIEW_REQUIRED;
      case "ReviewApprovalRecorded" -> com.smartgiclaims.domain.ReasonCode.REVIEW_APPROVAL_RECORDED;
      case "ReviewApprovedReason" -> com.smartgiclaims.domain.ReasonCode.REVIEW_APPROVED;
      case "ReviewDeniedReason" -> com.smartgiclaims.domain.ReasonCode.REVIEW_DENIED;
      case "PayoutFailedReason" -> com.smartgiclaims.domain.ReasonCode.PAYOUT_FAILED;
      case "ClaimSettledReason" -> com.smartgiclaims.domain.ReasonCode.CLAIM_SETTLED;
      default -> throw new IllegalStateException("unsupported Canton decision reason: " + value);
    };
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }

  private static <RequestT extends Message, ResponseT extends Message>
      MethodDescriptor<RequestT, ResponseT> unaryMethod(
          String service, String method, RequestT request, ResponseT response) {
    return method(MethodDescriptor.MethodType.UNARY, service, method, request, response);
  }

  private static <RequestT extends Message, ResponseT extends Message>
      MethodDescriptor<RequestT, ResponseT> serverStreamingMethod(
          String service, String method, RequestT request, ResponseT response) {
    return method(MethodDescriptor.MethodType.SERVER_STREAMING, service, method, request, response);
  }

  private static <RequestT extends Message, ResponseT extends Message>
      MethodDescriptor<RequestT, ResponseT> method(
          MethodDescriptor.MethodType type,
          String service,
          String method,
          RequestT request,
          ResponseT response) {
    return MethodDescriptor.<RequestT, ResponseT>newBuilder()
        .setType(type)
        .setFullMethodName(MethodDescriptor.generateFullMethodName(service, method))
        .setRequestMarshaller(ProtoUtils.marshaller(request))
        .setResponseMarshaller(ProtoUtils.marshaller(response))
        .build();
  }
}
