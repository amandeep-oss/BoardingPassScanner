"""Run the paired zip in CloudShell. No private key is included."""
import json, sys, zipfile, hashlib, time
import boto3
from botocore.exceptions import ClientError

REGION='us-east-1'
PREFIX='apps/boarding-pass-scanner/posters/'
STACK='boarding-posters-publisher'
def template(bucket,issuer,cn,expiry):
    base='arn:aws:s3:::'+bucket
    path=base+'/'+PREFIX
    art=path+'*.'+'?'*64+'.webp'
    catalog=path+'manifest.json'
    def grant(action,obj,condition=None):
        return dict(Effect='Allow',Action=action,Resource=obj,Condition={
            'DateLessThan':{'aws:CurrentTime':expiry},**(condition or {})})
    rights=[
        grant('s3:GetObject',[art,catalog]),
        grant('s3:PutObject',art,{'StringEquals':{'s3:if-none-match':'*'}}),
        grant('s3:PutObject',catalog,{'Null':{'s3:if-match':'false'}})]
    def attr(resource,field):
        return {'Fn::GetAtt':[resource,field]}
    anchor=attr('Anchor','TrustAnchorArn')
    role=attr('Publisher','Arn')
    trust=dict(Effect='Allow',Principal={'Service':'rolesanywhere.amazonaws.com'},
        Action=['sts:AssumeRole','sts:SetSourceIdentity','sts:TagSession'],
        Condition={'ArnEquals':{'aws:SourceArn':anchor},
                   'StringEquals':{'aws:PrincipalTag/x509Subject/CN':cn,
                                   'aws:SourceAccount':{'Ref':'AWS::AccountId'}},
                   'DateLessThan':{'aws:CurrentTime':expiry}})
    def resource(kind,**props):return dict(Type='AWS::'+kind,Properties=props)
    def policy(statements):return dict(Version='2012-10-17',Statement=statements)
    return dict(AWSTemplateFormatVersion='2010-09-09',Resources=dict(
        Anchor=resource('RolesAnywhere::TrustAnchor',Name=cn,Enabled=True,Source=dict(
            SourceType='CERTIFICATE_BUNDLE',SourceData=dict(X509CertificateData=issuer))),
        Publisher=resource('IAM::Role',AssumeRolePolicyDocument=policy([trust]),
            Policies=[dict(PolicyName='BoardingPostersOnly',PolicyDocument=policy(rights))]),
        Profile=resource('RolesAnywhere::Profile',Name=cn,Enabled=True,DurationSeconds=900,RoleArns=[role])),
        Outputs=dict(Anchor=dict(Value=anchor),Role=dict(Value=role),
                     Profile=dict(Value=attr('Profile','ProfileArn'))))

def outputs(stack):
    return {item['OutputKey']:item['OutputValue'] for item in stack['Outputs']}

def main():
    with zipfile.ZipFile(sys.argv[0]) as z:
        spec=json.loads(z.read('pair.json'))
    cn=spec['cn']
    cf=boto3.client('cloudformation',region_name=REGION)
    def fetch(name):
        return cf.describe_stacks(StackName=name)['Stacks'][0]
    origin=fetch('public-content-hosting')
    if not origin['StackId'].split(':')[4].endswith('4363'):
        sys.exit('Unexpected account. Stopping.')
    bucket=outputs(origin)['BucketName']
    s3=boto3.client('s3',region_name=REGION)
    doc=json.dumps(template(bucket,spec['issuer'],cn,spec['expiry']))
    try:current=fetch(STACK)
    except ClientError as e:
        if e.response['Error']['Code']!='ValidationError' or 'does not exist' not in str(e):raise
        current=None
    if current and {t['Key']:t['Value'] for t in current.get('Tags',[])}.get('Pairing')!=cn:
        sys.exit('An unrelated publisher exists. Nothing changed.')
    print('Account ending',origin['StackId'].split(':')[4][-4:],REGION,cn,flush=True)
    if '--revoke' in sys.argv:
        if not current:return
        if input('Type revoke to delete only the publisher stack: ').strip()=='revoke':
            cf.delete_stack(StackName=current['StackId'])
            cf.get_waiter('stack_delete_complete').wait(StackName=current['StackId'],WaiterConfig={'Delay':5,'MaxAttempts':100})
            print('Publisher removed. The artwork is unchanged.')
        return
    if time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime())>=spec['expiry']:sys.exit('Pairing expired.')
    if not current:
        current_manifest=s3.get_object(Bucket=bucket,Key=PREFIX+'manifest.json')['Body'].read()
        if json.loads(current_manifest).get('version')!=1:sys.exit('Unexpected poster catalog.')
        print('Target',bucket,PREFIX)
        print('Create a dedicated IAM role, Roles Anywhere trust anchor and profile.')
        print('This Mac can read and add poster WebPs and update only the poster manifest until',spec['expiry'])
        print('No IAM users or access keys. No app release will be published.')
        if input('Type authorize to proceed: ').strip()!='authorize':return
        cf.create_stack(StackName=STACK,TemplateBody=doc,Capabilities=['CAPABILITY_IAM'],
            Tags=[dict(Key='Pairing',Value=cn)],OnFailure='DELETE')
    for _ in range(100):
        current=fetch(STACK)
        if current['StackStatus']=='CREATE_COMPLETE':break
        if current['StackStatus']!='CREATE_IN_PROGRESS':
            for event in cf.describe_stack_events(StackName=STACK)['StackEvents']:
                if event['ResourceStatus']=='CREATE_FAILED':print(event.get('ResourceStatusReason','Create failed'))
            sys.exit('Publisher creation failed.')
        print('Waiting for publisher. Safe to rerun if disconnected.',flush=True)
        time.sleep(6)
    else:sys.exit('Still creating. Rerun this command.')
    print('Copy only the following resource identifiers to Codex. No credentials are included.')
    print(json.dumps(dict(outputs(current),Bucket=bucket),separators=(',',':')))
if __name__=='__main__':main()
