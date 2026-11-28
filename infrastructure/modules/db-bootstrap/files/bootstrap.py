import json, os, boto3, pymysql

def handler(event, context):
    secret = json.loads(
        boto3.client("secretsmanager").get_secret_value(
            SecretId=os.environ["RDS_SECRET_NAME"])["SecretString"])

    sql_path = os.path.join(os.path.dirname(__file__), "staging_tables.sql")
    with open(sql_path, "r", encoding="utf-8") as fh:
        sql = fh.read()

    conn = pymysql.connect(
        host=os.environ["RDS_PROXY_ENDPOINT"],
        port=3306,
        user=secret["username"],
        password=secret["password"],
        database=os.environ["RDS_DB_NAME"],
        connect_timeout=10,
        ssl={"ssl": {}},
    )
    try:
        with conn.cursor() as cur:
            for stmt in sql.split(";"):
                stmt = stmt.strip()
                if stmt:
                    cur.execute(stmt)
        conn.commit()
    finally:
        conn.close()

    return {"statusCode": 200, "body": "schema applied"}