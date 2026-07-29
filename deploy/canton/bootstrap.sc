import java.nio.file.{Files, Paths}

def main(): Unit = {
  Files.deleteIfExists(Paths.get("/tmp/smartgi-canton-ready"))
  nodes.local.start()
  bootstrap.synchronizer(
    synchronizerName = "smartgi",
    sequencers = Seq(sequencer1),
    mediators = Seq(mediator1),
    synchronizerOwners = Seq(sequencer1),
    synchronizerThreshold = PositiveInt.one,
    staticSynchronizerParameters = StaticSynchronizerParameters.defaults(CryptoConfig(), ProtocolVersion.forSynchronizer),
  )
  participant1.synchronizers.connect_local(sequencer1, alias = "smartgi")
  Seq(
    "SmartGiIssuer",
    "SmartGiPolicyholder",
    "SmartGiOracle",
    "SmartGiReviewerMaker",
    "SmartGiReviewerChecker",
    "SmartGiPayoutOperator",
    "SmartGiOutsider",
  ).foreach { name =>
    if (!participant1.parties.list().exists(_.party.filterString.startsWith(s"$name::"))) {
      participant1.parties.enable(name)
    }
  }
  Files.writeString(Paths.get("/tmp/smartgi-canton-ready"), "ready")
}