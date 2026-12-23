package groupbuy.market.plus.domain.trade.model.valobj;

/** 工作台在指定归属和活动范围内的组队总数与成团结果。 */
public record TeamCompletionStatisticsVO(long totalTeams, long completedTeams, long virtualCompletedTeams) {}
