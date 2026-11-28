output "state_machine_arn"  { value = aws_sfn_state_machine.main.arn }
output "state_machine_name" { value = aws_sfn_state_machine.main.name }
output "schedule_name"      { value = aws_scheduler_schedule.daily.name }