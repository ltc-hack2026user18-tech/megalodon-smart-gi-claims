package com.smartgiclaims.ledger.canton;

import com.daml.ledger.api.v2.CommandServiceOuterClass.SubmitAndWaitForTransactionRequest;
import com.daml.ledger.api.v2.CommandServiceOuterClass.SubmitAndWaitForTransactionResponse;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetActiveContractsRequest;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetActiveContractsResponse;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetLedgerEndRequest;
import com.daml.ledger.api.v2.StateServiceOuterClass.GetLedgerEndResponse;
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
import com.google.protobuf.Message;
import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.MethodDescriptor;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.protobuf.ProtoUtils;
import io.grpc.stub.ClientCalls;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class CantonPolicyRoundTrip {
  private static final String COMMAND_SERVICE = "com.daml.ledger.api.v2.CommandService";
  private static final String STATE_SERVICE = "com.daml.ledger.api.v2.StateService";

  private CantonPolicyRoundTrip() {}

  public static Result createAndRead(
      String host,
      int port,
      String packageId,
      String issuer,
      String policyholder,
      String oracle,
      String reviewerMaker,
      String reviewerChecker,
      String payoutOperator,
      String outsider,
      String policyId,
      Duration timeout) {
    requireText(host, "host");
    requireText(packageId, "packageId");
    requireText(issuer, "issuer");
    requireText(policyholder, "policyholder");
    requireText(oracle, "oracle");
    requireText(reviewerMaker, "reviewerMaker");
    requireText(reviewerChecker, "reviewerChecker");
    requireText(payoutOperator, "payoutOperator");
    requireText(outsider, "outsider");
    requireText(policyId, "policyId");
    Objects.requireNonNull(timeout, "timeout must not be null");

    Identifier templateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concreteTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier policyStatusId = new Identifier(packageId, "SmartGI.Policy", "PolicyStatus");
    Instant coverStartsAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    DamlRecord policy =
        new DamlRecord(
            new DamlRecord.Field("issuer", new Party(issuer)),
            new DamlRecord.Field("policyholder", new Party(policyholder)),
            new DamlRecord.Field("policyId", new Text(policyId)),
            new DamlRecord.Field("productVersion", new Text("weather-income-shield@1")),
            new DamlRecord.Field("coverStartsAt", Timestamp.fromInstant(coverStartsAt)),
            new DamlRecord.Field(
                "coverEndsAt", Timestamp.fromInstant(coverStartsAt.plus(7, ChronoUnit.DAYS))),
            new DamlRecord.Field("locationCommitment", new Text("location:blr-zone-java")),
            new DamlRecord.Field("rainfallThresholdMillimetres", new Int64(50)),
            new DamlRecord.Field("payoutCapMinorUnits", new Int64(100_000)),
            new DamlRecord.Field("metadataHash", new Text("sha256:" + policyId)),
            new DamlRecord.Field("status", new DamlEnum(policyStatusId, "Active")),
            new DamlRecord.Field("oracle", DamlOptional.of(new Party(oracle))),
            new DamlRecord.Field("processedEventIds", DamlOptional.of(DamlList.of())),
            new DamlRecord.Field(
                "reviewers",
                DamlOptional.of(DamlList.of(new Party(reviewerMaker), new Party(reviewerChecker)))),
            new DamlRecord.Field("payoutOperator", DamlOptional.of(new Party(payoutOperator))),
            new DamlRecord.Field("claimDecision", DamlOptional.EMPTY),
            new DamlRecord.Field("decisionReason", DamlOptional.EMPTY),
            new DamlRecord.Field("activeReviewId", DamlOptional.EMPTY),
            new DamlRecord.Field("reviewVoters", DamlOptional.of(DamlList.of())),
            new DamlRecord.Field("processedPayoutIds", DamlOptional.of(DamlList.of())),
            new DamlRecord.Field("payoutStatus", DamlOptional.EMPTY),
            new DamlRecord.Field("settlementReferenceHash", DamlOptional.EMPTY));
    CommandsSubmission commands =
        CommandsSubmission.create(
                "smart-gi-probe",
                "issue-" + UUID.randomUUID(),
                Optional.empty(),
                List.of(new CreateCommand(templateReference, policy)))
            .withWorkflowId("canton-java-compatibility")
            .withActAs(issuer);

    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      SubmitAndWaitForTransactionResponse submission =
          ClientCalls.blockingUnaryCall(
              channel,
              unaryMethod(
                  COMMAND_SERVICE,
                  "SubmitAndWaitForTransaction",
                  SubmitAndWaitForTransactionRequest.getDefaultInstance(),
                  SubmitAndWaitForTransactionResponse.getDefaultInstance()),
              callOptions(timeout),
              SubmitAndWaitForTransactionRequest.newBuilder()
                  .setCommands(commands.toProto())
                  .build());
      if (!submission.hasTransaction()) {
        throw new IllegalStateException("Canton returned no transaction for policy creation");
      }
      long activeAtOffset = submission.getTransaction().getOffset();
      return readAtOffset(
          channel,
          concreteTemplateId,
          issuer,
          policyholder,
          outsider,
          policyId,
          activeAtOffset,
          timeout);
    } finally {
      shutdown(channel);
    }
  }

  public static Result readExisting(
      String host,
      int port,
      String packageId,
      String issuer,
      String policyholder,
      String outsider,
      String policyId,
      Duration timeout) {
    requireText(host, "host");
    requireText(packageId, "packageId");
    requireText(issuer, "issuer");
    requireText(policyholder, "policyholder");
    requireText(outsider, "outsider");
    requireText(policyId, "policyId");
    Objects.requireNonNull(timeout, "timeout must not be null");

    Identifier concreteTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "DigitalPolicyAsset");
    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      long activeAtOffset = ledgerEnd(channel, timeout);
      return readAtOffset(
          channel,
          concreteTemplateId,
          issuer,
          policyholder,
          outsider,
          policyId,
          activeAtOffset,
          timeout);
    } finally {
      shutdown(channel);
    }
  }

  public static ObservationResult evaluateThresholdMetAndRejectDuplicate(
      String host,
      int port,
      String packageId,
      String issuer,
      String policyholder,
      String oracle,
      String policyContractId,
      String eventId,
      Duration timeout) {
    requireText(host, "host");
    requireText(packageId, "packageId");
    requireText(issuer, "issuer");
    requireText(policyholder, "policyholder");
    requireText(oracle, "oracle");
    requireText(policyContractId, "policyContractId");
    requireText(eventId, "eventId");
    Objects.requireNonNull(timeout, "timeout must not be null");

    Identifier policyTemplateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier observationTemplateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "OracleObservation");
    Identifier concretePolicyTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concreteObservationTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "OracleObservation");
    Identifier concreteDecisionTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "ClaimDecisionRecord");
    Instant observedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    DamlRecord observation =
        new DamlRecord(
            new DamlRecord.Field("oracle", new Party(oracle)),
            new DamlRecord.Field("issuer", new Party(issuer)),
            new DamlRecord.Field("eventId", new Text(eventId)),
            new DamlRecord.Field("observedAt", Timestamp.fromInstant(observedAt)),
            new DamlRecord.Field("locationCommitment", new Text("location:blr-zone-java")),
            new DamlRecord.Field("rainfallMillimetres", new Int64(55)),
            new DamlRecord.Field("sourceHash", new Text("sha256:" + eventId)));

    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      SubmitAndWaitForTransactionResponse observationSubmission =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "observe-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(new CreateCommand(observationTemplateReference, observation)))
                  .withWorkflowId("canton-java-observation")
                  .withActAs(oracle),
              timeout);
      String observationContractId =
          createdEvents(observationSubmission).stream()
              .filter(event -> event.getTemplateId().equals(concreteObservationTemplateId))
              .map(CreatedEvent::getContractId)
              .findFirst()
              .orElseThrow(() -> new IllegalStateException("observation contract was not created"));

      ExerciseCommand evaluateObservation =
          new ExerciseCommand(
              policyTemplateReference,
              policyContractId,
              "EvaluateObservation",
              new DamlRecord(
                  new DamlRecord.Field("observationCid", new ContractId(observationContractId))));
      SubmitAndWaitForTransactionResponse evaluation =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "evaluate-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(evaluateObservation))
                  .withWorkflowId("canton-java-evaluation")
                  .withActAs(issuer),
              timeout);
      List<CreatedEvent> evaluationEvents = createdEvents(evaluation);
      CreatedEvent updatedPolicy =
          singleCreatedEvent(evaluationEvents, concretePolicyTemplateId, "replacement policy");
      CreatedEvent decision =
          singleCreatedEvent(evaluationEvents, concreteDecisionTemplateId, "claim decision");

      DamlEnum policyStatus = enumField(updatedPolicy, "status");
      DamlOptional processedEventIds = optionalField(updatedPolicy, "processedEventIds");
      DamlEnum claimDecision = enumField(decision, "claimDecision");
      DamlEnum decisionReason = enumField(decision, "decisionReason");
      Int64 payoutAmount = int64Field(decision, "payoutAmountMinorUnits");

      boolean duplicateRejected;
      try {
        ExerciseCommand duplicateEvaluation =
            new ExerciseCommand(
                policyTemplateReference,
                updatedPolicy.getContractId(),
                "EvaluateObservation",
                new DamlRecord(
                    new DamlRecord.Field("observationCid", new ContractId(observationContractId))));
        submit(
            channel,
            CommandsSubmission.create(
                    "smart-gi-probe",
                    "duplicate-" + UUID.randomUUID(),
                    Optional.empty(),
                    List.of(duplicateEvaluation))
                .withWorkflowId("canton-java-duplicate-evaluation")
                .withActAs(issuer),
            timeout);
        duplicateRejected = false;
      } catch (StatusRuntimeException exception) {
        duplicateRejected = true;
      }

      return new ObservationResult(
          updatedPolicy.getContractId(),
          decision.getContractId(),
          policyStatus.getConstructor(),
          claimDecision.getConstructor(),
          decisionReason.getConstructor(),
          payoutAmount.getValue(),
          processedTextValues(processedEventIds),
          duplicateRejected);
    } finally {
      shutdown(channel);
    }
  }

  public static ReviewResult approveDeniedClaimWithMakerChecker(
      String host,
      int port,
      String packageId,
      String issuer,
      String policyholder,
      String oracle,
      String reviewerMaker,
      String reviewerChecker,
      String policyContractId,
      String eventId,
      String reviewId,
      Duration timeout) {
    requireText(host, "host");
    requireText(packageId, "packageId");
    requireText(issuer, "issuer");
    requireText(policyholder, "policyholder");
    requireText(oracle, "oracle");
    requireText(reviewerMaker, "reviewerMaker");
    requireText(reviewerChecker, "reviewerChecker");
    requireText(policyContractId, "policyContractId");
    requireText(eventId, "eventId");
    requireText(reviewId, "reviewId");
    Objects.requireNonNull(timeout, "timeout must not be null");

    Identifier policyTemplateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concretePolicyTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concreteReviewRequestTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "ReviewRequestRecord");
    Identifier concreteReviewDecisionTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "ReviewDecisionRecord");
    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      EvaluationEvents denied =
          evaluateObservation(
              channel, packageId, issuer, oracle, policyContractId, eventId, 20, timeout);
      Instant requestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
      ExerciseCommand requestReview =
          new ExerciseCommand(
              policyTemplateReference,
              denied.policy().getContractId(),
              "RequestReview",
              new DamlRecord(
                  new DamlRecord.Field("reviewId", new Text(reviewId)),
                  new DamlRecord.Field("reasonHash", new Text("sha256:" + reviewId)),
                  new DamlRecord.Field("requestedAt", Timestamp.fromInstant(requestedAt))));
      SubmitAndWaitForTransactionResponse reviewSubmission =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "request-review-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(requestReview))
                  .withWorkflowId("canton-java-review-request")
                  .withActAs(policyholder),
              timeout);
      List<CreatedEvent> reviewEvents = createdEvents(reviewSubmission);
      CreatedEvent reviewPolicy =
          singleCreatedEvent(reviewEvents, concretePolicyTemplateId, "review policy");
      singleCreatedEvent(reviewEvents, concreteReviewRequestTemplateId, "review request");

      Instant makerAt = requestedAt.plus(1, ChronoUnit.MINUTES);
      SubmitAndWaitForTransactionResponse makerSubmission =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "maker-review-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(
                          reviewDecisionCommand(
                              policyTemplateReference,
                              reviewPolicy.getContractId(),
                              reviewId,
                              reviewerMaker,
                              "sha256:maker-" + reviewId,
                              makerAt)))
                  .withWorkflowId("canton-java-maker-review")
                  .withActAs(reviewerMaker),
              timeout);
      List<CreatedEvent> makerEvents = createdEvents(makerSubmission);
      CreatedEvent makerPolicy =
          singleCreatedEvent(makerEvents, concretePolicyTemplateId, "maker policy");
      singleCreatedEvent(makerEvents, concreteReviewDecisionTemplateId, "maker decision");

      boolean duplicateReviewerRejected =
          submissionFails(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "duplicate-maker-review-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(
                          reviewDecisionCommand(
                              policyTemplateReference,
                              makerPolicy.getContractId(),
                              reviewId,
                              reviewerMaker,
                              "sha256:duplicate-maker-" + reviewId,
                              makerAt.plus(1, ChronoUnit.MINUTES))))
                  .withWorkflowId("canton-java-duplicate-maker-review")
                  .withActAs(reviewerMaker),
              timeout);

      Instant checkerAt = makerAt.plus(2, ChronoUnit.MINUTES);
      SubmitAndWaitForTransactionResponse checkerSubmission =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "checker-review-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(
                          reviewDecisionCommand(
                              policyTemplateReference,
                              makerPolicy.getContractId(),
                              reviewId,
                              reviewerChecker,
                              "sha256:checker-" + reviewId,
                              checkerAt)))
                  .withWorkflowId("canton-java-checker-review")
                  .withActAs(reviewerChecker),
              timeout);
      List<CreatedEvent> checkerEvents = createdEvents(checkerSubmission);
      CreatedEvent approvedPolicy =
          singleCreatedEvent(checkerEvents, concretePolicyTemplateId, "approved policy");
      singleCreatedEvent(checkerEvents, concreteReviewDecisionTemplateId, "checker decision");

      return new ReviewResult(
          approvedPolicy.getContractId(),
          enumField(approvedPolicy, "status").getConstructor(),
          requiredOptionalEnumConstructor(approvedPolicy, "claimDecision"),
          requiredOptionalEnumConstructor(approvedPolicy, "decisionReason"),
          optionalPartyValues(approvedPolicy, "reviewVoters"),
          duplicateReviewerRejected);
    } finally {
      shutdown(channel);
    }
  }

  public static SettlementResult failThenSettleAuthorizedClaim(
      String host,
      int port,
      String packageId,
      String payoutOperator,
      String policyContractId,
      Duration timeout) {
    requireText(host, "host");
    requireText(packageId, "packageId");
    requireText(payoutOperator, "payoutOperator");
    requireText(policyContractId, "policyContractId");
    Objects.requireNonNull(timeout, "timeout must not be null");

    Identifier policyTemplateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concretePolicyTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concreteSettlementTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "SettlementRecord");
    String failedPayoutId = "java-payout-failed-" + UUID.randomUUID();
    String successfulPayoutId = "java-payout-success-" + UUID.randomUUID();
    Instant failedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    ManagedChannel channel = NettyChannelBuilder.forAddress(host, port).usePlaintext().build();
    try {
      SubmitAndWaitForTransactionResponse failedSubmission =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "failed-settlement-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(
                          settlementCommand(
                              policyTemplateReference,
                              policyContractId,
                              failedPayoutId,
                              payoutOperator,
                              false,
                              "sha256:" + failedPayoutId,
                              failedAt)))
                  .withWorkflowId("canton-java-failed-settlement")
                  .withActAs(payoutOperator),
              timeout);
      List<CreatedEvent> failedEvents = createdEvents(failedSubmission);
      CreatedEvent failedPolicy =
          singleCreatedEvent(failedEvents, concretePolicyTemplateId, "failed payout policy");
      singleCreatedEvent(failedEvents, concreteSettlementTemplateId, "failed settlement");

      boolean duplicatePayoutRejected =
          submissionFails(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "duplicate-settlement-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(
                          settlementCommand(
                              policyTemplateReference,
                              failedPolicy.getContractId(),
                              failedPayoutId,
                              payoutOperator,
                              false,
                              "sha256:duplicate-" + failedPayoutId,
                              failedAt.plus(1, ChronoUnit.MINUTES))))
                  .withWorkflowId("canton-java-duplicate-settlement")
                  .withActAs(payoutOperator),
              timeout);

      Instant succeededAt = failedAt.plus(2, ChronoUnit.MINUTES);
      SubmitAndWaitForTransactionResponse successfulSubmission =
          submit(
              channel,
              CommandsSubmission.create(
                      "smart-gi-probe",
                      "successful-settlement-" + UUID.randomUUID(),
                      Optional.empty(),
                      List.of(
                          settlementCommand(
                              policyTemplateReference,
                              failedPolicy.getContractId(),
                              successfulPayoutId,
                              payoutOperator,
                              true,
                              "sha256:" + successfulPayoutId,
                              succeededAt)))
                  .withWorkflowId("canton-java-successful-settlement")
                  .withActAs(payoutOperator),
              timeout);
      List<CreatedEvent> successfulEvents = createdEvents(successfulSubmission);
      CreatedEvent settledPolicy =
          singleCreatedEvent(successfulEvents, concretePolicyTemplateId, "settled policy");
      singleCreatedEvent(successfulEvents, concreteSettlementTemplateId, "successful settlement");

      return new SettlementResult(
          enumField(failedPolicy, "status").getConstructor(),
          requiredOptionalEnumConstructor(failedPolicy, "claimDecision"),
          requiredOptionalEnumConstructor(failedPolicy, "payoutStatus"),
          settledPolicy.getContractId(),
          enumField(settledPolicy, "status").getConstructor(),
          requiredOptionalEnumConstructor(settledPolicy, "claimDecision"),
          requiredOptionalEnumConstructor(settledPolicy, "payoutStatus"),
          requiredOptionalEnumConstructor(settledPolicy, "decisionReason"),
          optionalTextValues(settledPolicy, "processedPayoutIds"),
          requiredOptionalText(settledPolicy, "settlementReferenceHash"),
          duplicatePayoutRejected);
    } finally {
      shutdown(channel);
    }
  }

  private static Result readAtOffset(
      ManagedChannel channel,
      Identifier concreteTemplateId,
      String issuer,
      String policyholder,
      String outsider,
      String policyId,
      long activeAtOffset,
      Duration timeout) {
    String contractId =
        findPolicy(channel, concreteTemplateId, issuer, policyId, activeAtOffset, timeout)
            .orElseThrow(() -> new IllegalStateException("issuer cannot read policy"));
    boolean policyholderVisible =
        findPolicy(channel, concreteTemplateId, policyholder, policyId, activeAtOffset, timeout)
            .equals(Optional.of(contractId));
    boolean outsiderVisible =
        findPolicy(channel, concreteTemplateId, outsider, policyId, activeAtOffset, timeout)
            .isPresent();
    return new Result(contractId, policyholderVisible, outsiderVisible);
  }

  private static SubmitAndWaitForTransactionResponse submit(
      ManagedChannel channel, CommandsSubmission commands, Duration timeout) {
    SubmitAndWaitForTransactionResponse response =
        ClientCalls.blockingUnaryCall(
            channel,
            unaryMethod(
                COMMAND_SERVICE,
                "SubmitAndWaitForTransaction",
                SubmitAndWaitForTransactionRequest.getDefaultInstance(),
                SubmitAndWaitForTransactionResponse.getDefaultInstance()),
            callOptions(timeout),
            SubmitAndWaitForTransactionRequest.newBuilder()
                .setCommands(commands.toProto())
                .build());
    if (!response.hasTransaction()) {
      throw new IllegalStateException("Canton returned no transaction for command submission");
    }
    return response;
  }

  private static EvaluationEvents evaluateObservation(
      ManagedChannel channel,
      String packageId,
      String issuer,
      String oracle,
      String policyContractId,
      String eventId,
      int rainfallMillimetres,
      Duration timeout) {
    Identifier policyTemplateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier observationTemplateReference =
        new Identifier("#smart-gi-claims", "SmartGI.Policy", "OracleObservation");
    Identifier concretePolicyTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "DigitalPolicyAsset");
    Identifier concreteObservationTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "OracleObservation");
    Identifier concreteDecisionTemplateId =
        new Identifier(packageId, "SmartGI.Policy", "ClaimDecisionRecord");
    Instant observedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    DamlRecord observation =
        new DamlRecord(
            new DamlRecord.Field("oracle", new Party(oracle)),
            new DamlRecord.Field("issuer", new Party(issuer)),
            new DamlRecord.Field("eventId", new Text(eventId)),
            new DamlRecord.Field("observedAt", Timestamp.fromInstant(observedAt)),
            new DamlRecord.Field("locationCommitment", new Text("location:blr-zone-java")),
            new DamlRecord.Field("rainfallMillimetres", new Int64(rainfallMillimetres)),
            new DamlRecord.Field("sourceHash", new Text("sha256:" + eventId)));
    SubmitAndWaitForTransactionResponse observationSubmission =
        submit(
            channel,
            CommandsSubmission.create(
                    "smart-gi-probe",
                    "observe-" + UUID.randomUUID(),
                    Optional.empty(),
                    List.of(new CreateCommand(observationTemplateReference, observation)))
                .withWorkflowId("canton-java-observation")
                .withActAs(oracle),
            timeout);
    String observationContractId =
        createdEvents(observationSubmission).stream()
            .filter(event -> event.getTemplateId().equals(concreteObservationTemplateId))
            .map(CreatedEvent::getContractId)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("observation contract was not created"));
    ExerciseCommand evaluateObservation =
        new ExerciseCommand(
            policyTemplateReference,
            policyContractId,
            "EvaluateObservation",
            new DamlRecord(
                new DamlRecord.Field("observationCid", new ContractId(observationContractId))));
    SubmitAndWaitForTransactionResponse evaluation =
        submit(
            channel,
            CommandsSubmission.create(
                    "smart-gi-probe",
                    "evaluate-" + UUID.randomUUID(),
                    Optional.empty(),
                    List.of(evaluateObservation))
                .withWorkflowId("canton-java-evaluation")
                .withActAs(issuer),
            timeout);
    List<CreatedEvent> evaluationEvents = createdEvents(evaluation);
    return new EvaluationEvents(
        singleCreatedEvent(evaluationEvents, concretePolicyTemplateId, "replacement policy"),
        singleCreatedEvent(evaluationEvents, concreteDecisionTemplateId, "claim decision"),
        observationContractId);
  }

  private static ExerciseCommand reviewDecisionCommand(
      Identifier policyTemplateReference,
      String policyContractId,
      String reviewId,
      String reviewer,
      String reasonHash,
      Instant decidedAt) {
    return new ExerciseCommand(
        policyTemplateReference,
        policyContractId,
        "SubmitReviewDecision",
        new DamlRecord(
            new DamlRecord.Field("reviewId", new Text(reviewId)),
            new DamlRecord.Field("reviewer", new Party(reviewer)),
            new DamlRecord.Field("approved", Bool.TRUE),
            new DamlRecord.Field("reasonHash", new Text(reasonHash)),
            new DamlRecord.Field("decidedAt", Timestamp.fromInstant(decidedAt))));
  }

  private static ExerciseCommand settlementCommand(
      Identifier policyTemplateReference,
      String policyContractId,
      String payoutId,
      String operator,
      boolean succeeded,
      String referenceHash,
      Instant recordedAt) {
    return new ExerciseCommand(
        policyTemplateReference,
        policyContractId,
        "RecordSettlement",
        new DamlRecord(
            new DamlRecord.Field("payoutId", new Text(payoutId)),
            new DamlRecord.Field("operator", new Party(operator)),
            new DamlRecord.Field("succeeded", Bool.of(succeeded)),
            new DamlRecord.Field("referenceHash", new Text(referenceHash)),
            new DamlRecord.Field("recordedAt", Timestamp.fromInstant(recordedAt))));
  }

  private static boolean submissionFails(
      ManagedChannel channel, CommandsSubmission commands, Duration timeout) {
    try {
      submit(channel, commands, timeout);
      return false;
    } catch (StatusRuntimeException exception) {
      return true;
    }
  }

  private static List<CreatedEvent> createdEvents(SubmitAndWaitForTransactionResponse response) {
    return response.getTransaction().getEventsList().stream()
        .filter(com.daml.ledger.api.v2.EventOuterClass.Event::hasCreated)
        .map(event -> CreatedEvent.fromProto(event.getCreated()))
        .toList();
  }

  private static CreatedEvent singleCreatedEvent(
      List<CreatedEvent> events, Identifier templateId, String label) {
    List<CreatedEvent> matches =
        events.stream().filter(event -> event.getTemplateId().equals(templateId)).toList();
    if (matches.size() != 1) {
      throw new IllegalStateException(
          "expected one " + label + " event, received " + matches.size());
    }
    return matches.getFirst();
  }

  private static DamlEnum enumField(CreatedEvent event, String fieldName) {
    if (event.getArguments().getFieldsMap().get(fieldName) instanceof DamlEnum value) {
      return value;
    }
    throw new IllegalStateException(fieldName + " is not a Daml enum");
  }

  private static DamlOptional optionalField(CreatedEvent event, String fieldName) {
    if (event.getArguments().getFieldsMap().get(fieldName) instanceof DamlOptional value) {
      return value;
    }
    throw new IllegalStateException(fieldName + " is not a Daml optional");
  }

  private static Int64 int64Field(CreatedEvent event, String fieldName) {
    if (event.getArguments().getFieldsMap().get(fieldName) instanceof Int64 value) {
      return value;
    }
    throw new IllegalStateException(fieldName + " is not a Daml Int64");
  }

  private static String requiredOptionalEnumConstructor(CreatedEvent event, String fieldName) {
    return optionalField(event, fieldName)
        .getValue()
        .filter(DamlEnum.class::isInstance)
        .map(DamlEnum.class::cast)
        .map(DamlEnum::getConstructor)
        .orElseThrow(() -> new IllegalStateException(fieldName + " is not a populated Daml enum"));
  }

  private static List<String> optionalPartyValues(CreatedEvent event, String fieldName) {
    return optionalField(event, fieldName)
        .toOptional(
            value ->
                value
                    .asList()
                    .orElseThrow(() -> new IllegalStateException(fieldName + " is not a list"))
                    .toList(
                        item -> {
                          if (item instanceof Party party) {
                            return party.getValue();
                          }
                          throw new IllegalStateException(fieldName + " contains a non-party");
                        }))
        .orElseGet(List::of);
  }

  private static List<String> optionalTextValues(CreatedEvent event, String fieldName) {
    return optionalField(event, fieldName)
        .toOptional(
            value ->
                value
                    .asList()
                    .orElseThrow(() -> new IllegalStateException(fieldName + " is not a list"))
                    .toList(
                        item -> {
                          if (item instanceof Text text) {
                            return text.getValue();
                          }
                          throw new IllegalStateException(fieldName + " contains a non-text value");
                        }))
        .orElseGet(List::of);
  }

  private static String requiredOptionalText(CreatedEvent event, String fieldName) {
    return optionalField(event, fieldName)
        .getValue()
        .filter(Text.class::isInstance)
        .map(Text.class::cast)
        .map(Text::getValue)
        .orElseThrow(() -> new IllegalStateException(fieldName + " is not populated text"));
  }

  private static List<String> processedTextValues(DamlOptional optional) {
    return optional
        .toOptional(
            value ->
                value
                    .asList()
                    .orElseThrow(() -> new IllegalStateException("processedEventIds is not a list"))
                    .toList(
                        item ->
                            item.asText()
                                .orElseThrow(
                                    () ->
                                        new IllegalStateException(
                                            "processedEventIds contains a non-text value"))
                                .getValue()))
        .orElseGet(List::of);
  }

  private static long ledgerEnd(ManagedChannel channel, Duration timeout) {
    GetLedgerEndResponse response =
        ClientCalls.blockingUnaryCall(
            channel,
            unaryMethod(
                STATE_SERVICE,
                "GetLedgerEnd",
                GetLedgerEndRequest.getDefaultInstance(),
                GetLedgerEndResponse.getDefaultInstance()),
            callOptions(timeout),
            GetLedgerEndRequest.getDefaultInstance());
    return response.getOffset();
  }

  private static Optional<String> findPolicy(
      ManagedChannel channel,
      Identifier concreteTemplateId,
      String party,
      String policyId,
      long activeAtOffset,
      Duration timeout) {
    CumulativeFilter filter =
        new CumulativeFilter(
            Map.of(), Map.of(), Optional.of(Filter.Wildcard.HIDE_CREATED_EVENT_BLOB));
    EventFormat eventFormat = new EventFormat(Map.of(party, filter), Optional.empty(), true);
    GetActiveContractsRequest request =
        GetActiveContractsRequest.newBuilder()
            .setActiveAtOffset(activeAtOffset)
            .setEventFormat(eventFormat.toProto())
            .build();
    Iterator<GetActiveContractsResponse> responses =
        ClientCalls.blockingServerStreamingCall(
            channel,
            serverStreamingMethod(
                STATE_SERVICE,
                "GetActiveContracts",
                GetActiveContractsRequest.getDefaultInstance(),
                GetActiveContractsResponse.getDefaultInstance()),
            callOptions(timeout),
            request);
    while (responses.hasNext()) {
      GetActiveContractsResponse response = responses.next();
      if (!response.hasActiveContract() || !response.getActiveContract().hasCreatedEvent()) {
        continue;
      }
      CreatedEvent event = CreatedEvent.fromProto(response.getActiveContract().getCreatedEvent());
      if (event.getTemplateId().equals(concreteTemplateId)
          && event.getArguments().getFieldsMap().get("policyId") instanceof Text policyIdValue
          && policyIdValue.getValue().equals(policyId)) {
        return Optional.of(event.getContractId());
      }
    }
    return Optional.empty();
  }

  private static <RequestT extends Message, ResponseT extends Message>
      MethodDescriptor<RequestT, ResponseT> unaryMethod(
          String service, String method, RequestT defaultRequest, ResponseT defaultResponse) {
    return method(
        MethodDescriptor.MethodType.UNARY, service, method, defaultRequest, defaultResponse);
  }

  private static <RequestT extends Message, ResponseT extends Message>
      MethodDescriptor<RequestT, ResponseT> serverStreamingMethod(
          String service, String method, RequestT defaultRequest, ResponseT defaultResponse) {
    return method(
        MethodDescriptor.MethodType.SERVER_STREAMING,
        service,
        method,
        defaultRequest,
        defaultResponse);
  }

  private static <RequestT extends Message, ResponseT extends Message>
      MethodDescriptor<RequestT, ResponseT> method(
          MethodDescriptor.MethodType type,
          String service,
          String method,
          RequestT defaultRequest,
          ResponseT defaultResponse) {
    return MethodDescriptor.<RequestT, ResponseT>newBuilder()
        .setType(type)
        .setFullMethodName(MethodDescriptor.generateFullMethodName(service, method))
        .setRequestMarshaller(ProtoUtils.marshaller(defaultRequest))
        .setResponseMarshaller(ProtoUtils.marshaller(defaultResponse))
        .build();
  }

  private static CallOptions callOptions(Duration timeout) {
    return CallOptions.DEFAULT.withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS);
  }

  private static void shutdown(ManagedChannel channel) {
    channel.shutdownNow();
    try {
      channel.awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
    }
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }

  public record Result(String contractId, boolean policyholderVisible, boolean outsiderVisible) {
    public Result {
      requireText(contractId, "contractId");
    }
  }

  public record ObservationResult(
      String policyContractId,
      String decisionContractId,
      String policyStatus,
      String claimDecision,
      String decisionReason,
      long payoutAmountMinorUnits,
      List<String> processedEventIds,
      boolean duplicateRejected) {
    public ObservationResult {
      requireText(policyContractId, "policyContractId");
      requireText(decisionContractId, "decisionContractId");
      requireText(policyStatus, "policyStatus");
      requireText(claimDecision, "claimDecision");
      requireText(decisionReason, "decisionReason");
      processedEventIds = List.copyOf(processedEventIds);
    }
  }

  public record ReviewResult(
      String policyContractId,
      String policyStatus,
      String claimDecision,
      String decisionReason,
      List<String> voters,
      boolean duplicateReviewerRejected) {
    public ReviewResult {
      requireText(policyContractId, "policyContractId");
      requireText(policyStatus, "policyStatus");
      requireText(claimDecision, "claimDecision");
      requireText(decisionReason, "decisionReason");
      voters = List.copyOf(voters);
    }
  }

  public record SettlementResult(
      String failedPolicyStatus,
      String failedClaimDecision,
      String failedPayoutStatus,
      String policyContractId,
      String policyStatus,
      String claimDecision,
      String payoutStatus,
      String decisionReason,
      List<String> processedPayoutIds,
      String settlementReferenceHash,
      boolean duplicatePayoutRejected) {
    public SettlementResult {
      requireText(failedPolicyStatus, "failedPolicyStatus");
      requireText(failedClaimDecision, "failedClaimDecision");
      requireText(failedPayoutStatus, "failedPayoutStatus");
      requireText(policyContractId, "policyContractId");
      requireText(policyStatus, "policyStatus");
      requireText(claimDecision, "claimDecision");
      requireText(payoutStatus, "payoutStatus");
      requireText(decisionReason, "decisionReason");
      processedPayoutIds = List.copyOf(processedPayoutIds);
      requireText(settlementReferenceHash, "settlementReferenceHash");
    }
  }

  private record EvaluationEvents(
      CreatedEvent policy, CreatedEvent decision, String observationContractId) {}
}
